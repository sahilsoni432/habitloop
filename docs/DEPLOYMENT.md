# AWS deployment

This guide deploys the HabitLoop development environment in `ap-south-1`. The Terraform configuration is in [`infra/terraform/envs/dev/`](../infra/terraform/envs/dev/); the architecture is shown in the [network diagram](architecture/network-diagram.drawio) ([PNG](architecture/network-diagram.png)).

## Prerequisites

- An AWS account with available Free Tier plan credits and permission to create the resources described below.
- AWS CLI v2 configured with credentials for that account.
- Terraform, Docker, Git, and Bash. On Windows, use Git Bash or WSL.
- `jq` for reading the subnet output in the database initialization command.

Free Plan credits are limited and do not guarantee a zero-cost deployment. Review current AWS pricing and billing, and destroy the environment when you are finished.

Some AWS accounts cannot create CloudFront distributions until account verification is complete. Set `ENABLE_CLOUDFRONT=false` if the account is not ready; without CloudFront, the app uses the public ALB over HTTP, not HTTPS. The S3 bucket remains private and frontend uploads still work.

Set the region and run these commands from the repository root in Bash:

```bash
export AWS_REGION=ap-south-1
ENABLE_CLOUDFRONT=true  # false if the account cannot create CloudFront yet
TF_DIR=infra/terraform/envs/dev
IMAGE_TAG="$(git rev-parse --short HEAD)"
```

The image scripts use this short Git revision as the immutable image tag and skip tags that already exist. Deploy from the intended source revision.

## Deploy

1. Initialize and apply Terraform with ECS services parked. The first apply creates the infrastructure and task definitions; no application containers are started yet.

   ```bash
   terraform -chdir="$TF_DIR" init
   terraform -chdir="$TF_DIR" apply \
     -var="image_tag=${IMAGE_TAG}" \
     -var="enable_cloudfront=${ENABLE_CLOUDFRONT}"
   ```

2. Build and push the service, gateway, and web images to the ECR repositories created by Terraform.

   ```bash
   bash scripts/push-images.sh
   ```

3. Upload the web image's static client assets to the private frontend bucket.

   ```bash
   bash scripts/upload-frontend.sh "$IMAGE_TAG"
   ```

4. Run the one-off database initialization task in the app subnets. The dev network routes these subnets through the internet gateway, so Fargate tasks need a public IP. Wait for the task to stop and check its container exit code before continuing.

   ```bash
   APP_SUBNETS="$(terraform -chdir="$TF_DIR" output -json private_app_subnet_ids | jq -r 'join(",")')"
   APP_SECURITY_GROUP="$(terraform -chdir="$TF_DIR" output -raw app_security_group_id)"
   CLUSTER="$(terraform -chdir="$TF_DIR" output -raw ecs_cluster_arn)"
   DB_INIT_TASK="$(terraform -chdir="$TF_DIR" output -raw db_init_task_definition_arn)"
   DB_INIT_ARN="$(aws ecs run-task \
     --region "$AWS_REGION" \
     --cluster "$CLUSTER" \
     --task-definition "$DB_INIT_TASK" \
     --launch-type FARGATE \
     --network-configuration "awsvpcConfiguration={subnets=[${APP_SUBNETS}],securityGroups=[${APP_SECURITY_GROUP}],assignPublicIp=ENABLED}" \
     --query 'tasks[0].taskArn' \
     --output text)"
   aws ecs wait tasks-stopped --region "$AWS_REGION" --cluster "$CLUSTER" --tasks "$DB_INIT_ARN"
   aws ecs describe-tasks --region "$AWS_REGION" --cluster "$CLUSTER" --tasks "$DB_INIT_ARN" \
     --query 'tasks[0].containers[*].[name,exitCode]' --output table
   ```

5. Start the services and wait for the public app URL to become available.

   ```bash
   terraform -chdir="$TF_DIR" apply \
     -var="image_tag=${IMAGE_TAG}" \
     -var="service_desired_count=1" \
     -var="enable_cloudfront=${ENABLE_CLOUDFRONT}"
   terraform -chdir="$TF_DIR" output -raw app_url
   ```

   Open the printed `app_url` in a browser. ECS startup can take several minutes. If CloudFront is enabled, distribution deployment can also take several minutes.

6. Wait for every service to stabilize, force one new deployment per service, and wait for them all to stabilize again. Service Connect peers starting together can miss each other on their first start.

   ```bash
   CLUSTER="$(terraform -chdir="$TF_DIR" output -raw ecs_cluster_arn)"
   SERVICE_ARNS="$(aws ecs list-services --region "$AWS_REGION" --cluster "$CLUSTER" \
     --query 'serviceArns[]' --output text)"
   aws ecs wait services-stable --region "$AWS_REGION" --cluster "$CLUSTER" --services $SERVICE_ARNS
   for SERVICE_ARN in $SERVICE_ARNS; do
     aws ecs update-service --region "$AWS_REGION" --cluster "$CLUSTER" \
       --service "$SERVICE_ARN" --force-new-deployment
   done
   aws ecs wait services-stable --region "$AWS_REGION" --cluster "$CLUSTER" --services $SERVICE_ARNS
   ```

## Park, wake, and destroy

Parking scales ECS services to zero; it does not stop or remove the other AWS resources, which may continue to incur charges. Use the same image tag when applying changes:

```bash
# Park compute when you are not using the app.
terraform -chdir="$TF_DIR" apply \
  -var="image_tag=${IMAGE_TAG}" \
  -var="service_desired_count=0" \
  -var="enable_cloudfront=${ENABLE_CLOUDFRONT}"

# Wake compute again.
terraform -chdir="$TF_DIR" apply \
  -var="image_tag=${IMAGE_TAG}" \
  -var="service_desired_count=1" \
  -var="enable_cloudfront=${ENABLE_CLOUDFRONT}"
```

When finished, destroy the development environment to stop ongoing resource charges:

```bash
terraform -chdir="$TF_DIR" destroy \
  -var="image_tag=${IMAGE_TAG}" \
  -var="enable_cloudfront=${ENABLE_CLOUDFRONT}"
```

Confirm the destroy prompt only when you are ready to remove the environment and its data.
After Terraform finishes, delete the Container Insights log group that Terraform does not manage:

```bash
aws logs delete-log-group --region "$AWS_REGION" \
  --log-group-name "/aws/ecs/containerinsights/habitloop-dev-cluster/performance"
```

## Infrastructure map

| Requirement | Infrastructure area | Terraform module |
| --- | --- | --- |
| Network | VPC, two AZs, subnet tiers, routes, and gateway endpoints | `network` |
| Security groups | Network traffic boundaries and security groups | `network`, `security` |
| Data stores | PostgreSQL and analytics DynamoDB | `data` |
| Container images | Container image repositories | `ecr` |
| Compute | ECS Fargate services, database initialization task, and Service Connect | `ecs` |
| Load balancing | Application Load Balancer and routing | `alb` |
| Frontend delivery | Frontend S3 bucket, CloudFront, and origin access control | `frontend` |
| Messaging | EventBridge, SQS queues/DLQs, and normalizer Lambda | `messaging` |
| Secrets | Application secrets | `secrets` |
| IAM | ECS and Lambda IAM roles and permissions | `security` |
| Observability | CloudWatch logs, dashboard, and alarms | `observability` |

## Security notes

- With CloudFront enabled, browser traffic to CloudFront is HTTPS-only (HTTP viewers are redirected), while CloudFront connects to the ALB origin over HTTP; this is not end-to-end TLS. With CloudFront disabled, the app is served directly from the public ALB over HTTP.
- With CloudFront enabled, the ALB security group allows ingress from the CloudFront managed prefix list and listener rules require the private `X-Origin-Verify` header. Without CloudFront, ALB port 80 is open to `0.0.0.0/0` and the listener rules do not require that header. Keep the sensitive `origin_verify_header_value` output private.
- RDS and the frontend S3 bucket use encryption at rest; DynamoDB encryption at rest is enabled by the service default. The S3 bucket blocks public access; when CloudFront is enabled, OAC grants it access to frontend objects.
- SQS queues use SSE-SQS encryption at rest.
- Keep AWS credentials and Terraform state private. Do not put credentials, tokens, or the origin verification header in source control, screenshots, or shared logs.
- The development app subnets use public IPs and an Internet Gateway to avoid NAT Gateway cost. The diagram labels a NAT Gateway as the production network design.

## Issues found only on AWS

- nginx must use HTTP/1.1 to communicate with Envoy; otherwise Envoy returns `426`.
- EventBridge cannot deliver to queues encrypted with the AWS-managed KMS key, so SQS uses SSE-SQS.
- The session cookie is `Secure` only when the app is served over HTTPS.
- CloudFront managed policies are looked up by name.

## Deployment evidence

Console screenshots in `docs/deployment/` and `HabitLoop_Demo_Recording.mp4` are included in the submission package, not in Git. The video was recorded against this environment on 28 Nov 2026; the environment was destroyed afterwards, so the CloudFront URL shown in the video is no longer live.

| File | Shows |
| --- | --- |
| 01-vpc-resource-map | VPC, 2 AZs, 3 subnet tiers |
| 02-subnets | 6 subnets and CIDRs |
| 03-route-tables | app route 0.0.0.0/0 → IGW; S3/DynamoDB endpoints |
| 04-nacls | data NACL allows 5432 only from app subnets |
| 05-sg-alb | ALB ingress only from CloudFront prefix list |
| 06-sg-app | app ports only from ALB SG |
| 07-alb-listener | rules require X-Origin-Verify (value redacted); default 403 |
| 08-target-groups | healthy targets |
| 09-ecs-services | 8 Fargate services 1/1 |
| 10-ecs-task-definition | secrets from Secrets Manager ARNs |
| 11-ecs-autoscaling | CPU target tracking 60% |
| 12a-ecr | 8 repositories, immutable tags |
| 12b-ecr | image tagged with Git SHA |
| 13a-rds | PostgreSQL, internet access disabled |
| 13b-rds | encryption at rest, t4g.micro single-AZ |
| 13c-rds | subnet group with data subnets only |
| 14a-dynamodb | analytics table keys |
| 14b-dynamodb | TTL and encryption |
| 14c-dynamodb | items written by event pipeline |
| 15-eventbridge | habitloop-bus, 4 rules |
| 16a-sqs | queues with SSE-SQS |
| 16b-sqs | DLQ redrive |
| 17a-lambda | EventBridge trigger, SQS destination |
| 17b-lambda | Java 21 runtime |
| 18-secrets | app secrets, no values shown |
| 19a-iam-roles | per-service roles |
| 19b-iam-roles | least-privilege policy (analytics task) |
| 20a-cloudfront | behaviours (static → S3, rest → ALB) |
| 20b-cloudfront | origins with OAC |
| 21a-s3 | Block Public Access on |
| 21b-s3 | bucket policy allows CloudFront only |
| 22-cloudwatch-dashboard | service metrics |
| 23-cloudwatch-alarms | alarms OK |
| 24-app-dashboard | app running on the CloudFront URL |
