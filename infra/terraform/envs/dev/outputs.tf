output "vpc_id" {
  description = "HabitLoop development VPC ID."
  value       = module.network.vpc_id
}

output "public_subnet_ids" {
  description = "Public subnet IDs."
  value       = module.network.public_subnet_ids
}

output "private_app_subnet_ids" {
  description = "Private application subnet IDs."
  value       = module.network.private_app_subnet_ids
}

output "private_data_subnet_ids" {
  description = "Private data subnet IDs."
  value       = module.network.private_data_subnet_ids
}

output "alb_security_group_id" {
  description = "Security group ID for the ALB."
  value       = module.security.alb_security_group_id
}

output "app_security_group_id" {
  description = "Security group ID for application workloads."
  value       = module.security.app_security_group_id
}

output "rds_security_group_id" {
  description = "Security group ID for RDS."
  value       = aws_security_group.rds.id
}

output "ecs_task_execution_role_arn" {
  description = "ARN of the ECS task execution role."
  value       = module.security.ecs_task_execution_role_arn
}

output "ecs_task_role_arns" {
  description = "ARNs of ECS task roles keyed by service."
  value       = module.security.ecs_task_role_arns
}

output "ecr_repository_urls" {
  description = "ECR repository URLs keyed by image name."
  value       = module.ecr.repository_urls
}

output "rds_address" {
  description = "RDS endpoint hostname."
  value       = module.data.rds_address
}

output "analytics_table_arn" {
  description = "ARN of the analytics DynamoDB table."
  value       = module.data.analytics_table_arn
}

output "event_bus_arn" {
  description = "ARN of the HabitLoop EventBridge bus."
  value       = module.messaging.event_bus_arn
}

output "activity_log_requests_queue_url" {
  value = module.messaging.activity_log_requests_queue_url
}

output "analytics_events_queue_url" {
  value = module.messaging.analytics_events_queue_url
}

output "normalizer_function_name" {
  value = module.messaging.normalizer_function_name
}

output "alb_dns_name" {
  description = "DNS name of the public application load balancer."
  value       = module.alb.load_balancer_dns_name
}

output "app_url" {
  description = "Public URL of the HabitLoop application."
  value       = var.enable_cloudfront ? "https://${module.frontend.distribution_domain_name}" : "http://${module.alb.load_balancer_dns_name}"
}

output "frontend_bucket_name" {
  description = "S3 bucket used to host frontend client assets."
  value       = module.frontend.bucket_name
}

output "origin_verify_header_value" {
  description = "Value CloudFront must send in the X-Origin-Verify header."
  value       = module.alb.origin_verify_header_value
  sensitive   = true
}

output "ecs_cluster_arn" {
  description = "ARN of the HabitLoop ECS cluster."
  value       = module.ecs.cluster_arn
}

output "db_init_task_definition_arn" {
  description = "Task definition ARN for database initialization."
  value       = module.ecs.db_init_task_definition_arn
}
