output "cluster_arn" {
  description = "ARN of the HabitLoop ECS cluster."
  value       = aws_ecs_cluster.this.arn
}

output "cluster_name" {
  description = "Name of the HabitLoop ECS cluster."
  value       = aws_ecs_cluster.this.name
}

output "service_names" {
  description = "ECS service names keyed by workload."
  value       = { for name, service in aws_ecs_service.this : name => service.name }
}

output "service_log_group_names" {
  description = "CloudWatch log group names keyed by workload."
  value       = { for name, log_group in aws_cloudwatch_log_group.service : name => log_group.name }
}

output "db_init_task_definition_arn" {
  description = "Task definition ARN for the idempotent database initializer."
  value       = aws_ecs_task_definition.db_init.arn
}

output "service_connect_namespace_arn" {
  description = "ARN of the ECS Service Connect HTTP namespace."
  value       = aws_service_discovery_http_namespace.this.arn
}
