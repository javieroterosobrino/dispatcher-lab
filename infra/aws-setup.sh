#!/usr/bin/env bash
# One-time AWS setup for Dispatcher Lab. Run it in AWS CloudShell (or anywhere with the AWS CLI
# and admin credentials). Every step is idempotent: re-running skips what already exists.
#
#   bash aws-setup.sh bootstrap <alert-email>   # ECR, GitHub OIDC, IAM roles, budget alert
#   bash aws-setup.sh function                  # Lambda function + public URL (after the first image push)
#
# 1024 MB also doubles the CPU share: cold starts ~1.7 s instead of timing out at 512 MB.
#
# Nothing here stores long-lived credentials: GitHub Actions assumes the deploy role through OIDC,
# and that role can only push to one ECR repository and update one Lambda function.
set -euo pipefail

REGION="${AWS_REGION:-eu-north-1}"
GITHUB_REPO="javieroterosobrino/dispatcher-lab"
# GitHub's "immutable subject" OIDC format pins owner and repository by numeric ID, so a renamed
# or re-created repository cannot impersonate this one. See:
#   gh api repos/$GITHUB_REPO/actions/oidc/customization/sub
GITHUB_REPO_IMMUTABLE="javieroterosobrino@313784616/dispatcher-lab@1475413293"
NAME="dispatcher-lab"
DEPLOY_ROLE="${NAME}-github-deploy"
EXEC_ROLE="${NAME}-lambda-exec"
ALLOWED_ORIGINS="https://www.javierotero.dev,https://javierotero.dev,http://localhost:4321"

export AWS_REGION="$REGION" AWS_PAGER=""
ACCOUNT="$(aws sts get-caller-identity --query Account --output text)"
OIDC_ARN="arn:aws:iam::${ACCOUNT}:oidc-provider/token.actions.githubusercontent.com"
ECR_ARN="arn:aws:ecr:${REGION}:${ACCOUNT}:repository/${NAME}"
FN_ARN="arn:aws:lambda:${REGION}:${ACCOUNT}:function:${NAME}"

log() { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }

bootstrap() {
  local email="${1:?usage: aws-setup.sh bootstrap <alert-email>}"

  log "ECR repository ${NAME}"
  if ! aws ecr describe-repositories --repository-names "$NAME" >/dev/null 2>&1; then
    aws ecr create-repository --repository-name "$NAME" \
      --image-scanning-configuration scanOnPush=true --image-tag-mutability MUTABLE >/dev/null
  fi
  aws ecr put-lifecycle-policy --repository-name "$NAME" --lifecycle-policy-text \
    '{"rules":[{"rulePriority":1,"description":"Keep the 5 most recent images","selection":{"tagStatus":"any","countType":"imageCountMoreThan","countNumber":5},"action":{"type":"expire"}}]}' >/dev/null

  log "GitHub OIDC identity provider"
  if ! aws iam get-open-id-connect-provider --open-id-connect-provider-arn "$OIDC_ARN" >/dev/null 2>&1; then
    aws iam create-open-id-connect-provider \
      --url https://token.actions.githubusercontent.com --client-id-list sts.amazonaws.com >/dev/null
  fi

  log "Deploy role ${DEPLOY_ROLE} (only pushes from ${GITHUB_REPO}@main)"
  cat > /tmp/deploy-trust.json <<EOF
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Principal": { "Federated": "${OIDC_ARN}" },
    "Action": "sts:AssumeRoleWithWebIdentity",
    "Condition": {
      "StringEquals": {
        "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
        "token.actions.githubusercontent.com:sub": [
          "repo:${GITHUB_REPO_IMMUTABLE}:ref:refs/heads/main",
          "repo:${GITHUB_REPO}:ref:refs/heads/main"
        ]
      }
    }
  }]
}
EOF
  if ! aws iam get-role --role-name "$DEPLOY_ROLE" >/dev/null 2>&1; then
    aws iam create-role --role-name "$DEPLOY_ROLE" --assume-role-policy-document file:///tmp/deploy-trust.json \
      --description "GitHub Actions deploys of ${GITHUB_REPO}" >/dev/null
  else
    aws iam update-assume-role-policy --role-name "$DEPLOY_ROLE" --policy-document file:///tmp/deploy-trust.json
  fi
  cat > /tmp/deploy-policy.json <<EOF
{
  "Version": "2012-10-17",
  "Statement": [
    { "Effect": "Allow", "Action": "ecr:GetAuthorizationToken", "Resource": "*" },
    { "Effect": "Allow",
      "Action": ["ecr:BatchCheckLayerAvailability", "ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer",
                 "ecr:InitiateLayerUpload", "ecr:UploadLayerPart", "ecr:CompleteLayerUpload", "ecr:PutImage"],
      "Resource": "${ECR_ARN}" },
    { "Effect": "Allow",
      "Action": ["lambda:GetFunction", "lambda:GetFunctionConfiguration", "lambda:UpdateFunctionCode",
                 "lambda:GetFunctionUrlConfig"],
      "Resource": "${FN_ARN}" }
  ]
}
EOF
  aws iam put-role-policy --role-name "$DEPLOY_ROLE" --policy-name deploy --policy-document file:///tmp/deploy-policy.json

  log "Lambda execution role ${EXEC_ROLE} (CloudWatch logs only)"
  if ! aws iam get-role --role-name "$EXEC_ROLE" >/dev/null 2>&1; then
    aws iam create-role --role-name "$EXEC_ROLE" --assume-role-policy-document \
      '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"lambda.amazonaws.com"},"Action":"sts:AssumeRole"}]}' >/dev/null
    aws iam attach-role-policy --role-name "$EXEC_ROLE" \
      --policy-arn arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole
  fi

  log "Monthly budget alert (1 USD) to ${email}"
  if ! aws budgets describe-budget --account-id "$ACCOUNT" --budget-name "${NAME}-monthly" >/dev/null 2>&1; then
    aws budgets create-budget --account-id "$ACCOUNT" \
      --budget "{\"BudgetName\":\"${NAME}-monthly\",\"BudgetLimit\":{\"Amount\":\"1\",\"Unit\":\"USD\"},\"TimeUnit\":\"MONTHLY\",\"BudgetType\":\"COST\"}" \
      --notifications-with-subscribers "[
        {\"Notification\":{\"NotificationType\":\"ACTUAL\",\"ComparisonOperator\":\"GREATER_THAN\",\"Threshold\":1,\"ThresholdType\":\"PERCENTAGE\"},
         \"Subscribers\":[{\"SubscriptionType\":\"EMAIL\",\"Address\":\"${email}\"}]},
        {\"Notification\":{\"NotificationType\":\"FORECASTED\",\"ComparisonOperator\":\"GREATER_THAN\",\"Threshold\":100,\"ThresholdType\":\"PERCENTAGE\"},
         \"Subscribers\":[{\"SubscriptionType\":\"EMAIL\",\"Address\":\"${email}\"}]}
      ]"
  fi

  log "Done. Set this GitHub repository variable:"
  echo "  AWS_DEPLOY_ROLE_ARN = arn:aws:iam::${ACCOUNT}:role/${DEPLOY_ROLE}"
}

function_() {
  local image="${ACCOUNT}.dkr.ecr.${REGION}.amazonaws.com/${NAME}:latest"
  aws ecr describe-images --repository-name "$NAME" --image-ids imageTag=latest >/dev/null 2>&1 \
    || { echo "No ${image} yet: merge to main so the deploy workflow pushes it first."; exit 1; }

  log "Lambda function ${NAME}"
  if ! aws lambda get-function --function-name "$NAME" >/dev/null 2>&1; then
    aws lambda create-function --function-name "$NAME" \
      --package-type Image --code ImageUri="$image" --architectures arm64 \
      --role "arn:aws:iam::${ACCOUNT}:role/${EXEC_ROLE}" \
      --memory-size 1024 --timeout 15 \
      --environment "{\"Variables\":{\"ALLOWED_ORIGINS\":\"${ALLOWED_ORIGINS}\",\"TRUST_FORWARDED_FOR\":\"true\",\"REQUESTS_PER_MINUTE\":\"60\"}}" \
      --description "Dispatcher Lab API (Spring Boot native)" >/dev/null
    aws lambda wait function-active-v2 --function-name "$NAME"
  fi

  log "Log retention: 14 days"
  aws logs create-log-group --log-group-name "/aws/lambda/${NAME}" 2>/dev/null || true
  aws logs put-retention-policy --log-group-name "/aws/lambda/${NAME}" --retention-in-days 14

  log "Public function URL"
  if ! aws lambda get-function-url-config --function-name "$NAME" >/dev/null 2>&1; then
    aws lambda create-function-url-config --function-name "$NAME" --auth-type NONE >/dev/null
    aws lambda add-permission --function-name "$NAME" --statement-id public-url \
      --action lambda:InvokeFunctionUrl --principal '*' --function-url-auth-type NONE >/dev/null
    aws lambda add-permission --function-name "$NAME" --statement-id public-url-invoke \
      --action lambda:InvokeFunction --principal '*' --invoked-via-function-url >/dev/null 2>&1 || true
  fi
  local url
  url="$(aws lambda get-function-url-config --function-name "$NAME" --query FunctionUrl --output text)"
  echo "Function URL: ${url}"
  echo "Ping:         $(curl -s "${url%/}/api/v1/ping")"
}

case "${1:-}" in
  bootstrap) shift; bootstrap "$@" ;;
  function)  function_ ;;
  *) echo "usage: $0 {bootstrap <alert-email>|function}"; exit 1 ;;
esac
