# AWS deployment

This guide deploys the HabitLoop development environment in `ap-south-1`. The Terraform configuration is in [`infra/terraform/envs/dev/`](../infra/terraform/envs/dev/); the architecture is shown in the [network diagram](architecture/network-diagram.drawio).

## Prerequisites

- An AWS account with available Free Tier plan credits and permission to create the resources described below.
- AWS CLI v2 configured with credentials for that account.
- Terraform, Docker, Git, and Bash. On Windows, use Git Bash or WSL.
- `jq` for reading the subnet output in the database initialization command.

Free Plan credits are limited and do not guarantee a zero-cost deployment. Review current AWS pricing and billing, and destroy the environment when you are finished.

Some AWS accounts cannot create CloudFront distributions until account verification is complete. The dev environment defaults to `enable_cloudfront=false`, so it uses the public ALB over HTTP instead; this fallback is not HTTPS. The S3 bucket remains private and frontend uploads still work. After AWS verifies the account, enable CloudFront with `-var="enable_cloudfront=true"` on Terraform applies. Keep passing the flag on future applies (or set it in an untracked `terraform.tfvars`) so Terraform does not disable CloudFront again.

Set the region and run these commands from the repository root in Bash:

```bash
export AWS_REGION=ap-south-1
TF_DIR=infra/terraform/envs/dev
IMAGE_TAG="$(git rev-parse --short HEAD)"
```

The image scripts use this short Git revision as the immutable image tag and skip tags that already exist. Deploy from the intended source revision.

## Deploy

1. Initialize and apply Terraform with ECS services parked. The first apply creates the infrastructure and task definitions; no application containers are started yet.

   ```bash
   terraform -chdir="$TF_DIR" init
   terraform -chdir="$TF_DIR" apply -var="image_tag=${IMAGE_TAG}"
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
     -var="service_desired_count=1"
   terraform -chdir="$TF_DIR" output -raw app_url
   ```

   Open the printed `app_url` in a browser. ECS startup can take several minutes. If CloudFront is enabled, distribution deployment can also take several minutes.

To enable CloudFront later, after AWS account verification, apply with the same image tag and desired service count:

```bash
terraform -chdir="$TF_DIR" apply \
  -var="image_tag=${IMAGE_TAG}" \
  -var="service_desired_count=1" \
  -var="enable_cloudfront=true"
```

Terraform then creates the distribution and S3 origin access policy, restricts ALB ingress to CloudFront, and changes `app_url` to the HTTPS CloudFront URL.

## Park, wake, and destroy

Parking scales ECS services to zero; it does not stop or remove the other AWS resources, which may continue to incur charges. Use the same image tag when applying changes:

```bash
# Park compute when you are not using the app.
terraform -chdir="$TF_DIR" apply \
  -var="image_tag=${IMAGE_TAG}" \
  -var="service_desired_count=0"

# Wake compute again.
terraform -chdir="$TF_DIR" apply \
  -var="image_tag=${IMAGE_TAG}" \
  -var="service_desired_count=1"
```

When finished, destroy the development environment to stop ongoing resource charges:

```bash
terraform -chdir="$TF_DIR" destroy -var="image_tag=${IMAGE_TAG}"
```

Confirm the destroy prompt only when you are ready to remove the environment and its data.

## AWS-1–AWS-11 infrastructure map

The delivery checklist maps to these Terraform modules:

| Checklist | Infrastructure area | Terraform module |
| --- | --- | --- |
| AWS-1 | VPC, two AZs, subnet tiers, routes, and gateway endpoints | `network` |
| AWS-2 | Network traffic boundaries and security groups | `network`, `security` |
| AWS-3 | PostgreSQL and analytics DynamoDB | `data` |
| AWS-4 | Container image repositories | `ecr` |
| AWS-5 | ECS Fargate services, database initialization task, and Service Connect | `ecs` |
| AWS-6 | Application Load Balancer and routing | `alb` |
| AWS-7 | Frontend S3 bucket, CloudFront, and origin access control | `frontend` |
| AWS-8 | EventBridge, SQS queues/DLQs, and normalizer Lambda | `messaging` |
| AWS-9 | Application secrets | `secrets` |
| AWS-10 | ECS and Lambda IAM roles and permissions | `security` |
| AWS-11 | CloudWatch logs, dashboard, and alarms | `observability` |

## Security notes

- With CloudFront enabled, browser traffic to CloudFront is HTTPS-only (HTTP viewers are redirected), while CloudFront connects to the ALB origin over HTTP; this is not end-to-end TLS. With CloudFront disabled, the app is served directly from the public ALB over HTTP.
- With CloudFront enabled, the ALB security group allows ingress from the CloudFront managed prefix list and listener rules require the private `X-Origin-Verify` header. Without CloudFront, ALB port 80 is open to `0.0.0.0/0` and the listener rules do not require that header. Keep the sensitive `origin_verify_header_value` output private.
- RDS and the frontend S3 bucket use encryption at rest; DynamoDB encryption at rest is enabled by the service default. The S3 bucket blocks public access; when CloudFront is enabled, OAC grants it access to frontend objects.
- Keep AWS credentials and Terraform state private. Do not put credentials, tokens, or the origin verification header in source control, screenshots, or shared logs.
- The development app subnets use public IPs and an Internet Gateway to avoid NAT Gateway cost. The diagram labels a NAT Gateway as the production network design.

## Screenshots

Deployment screenshots will be added as PNG files under [`docs/deployment/`](deployment/).
