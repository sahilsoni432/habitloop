variable "name_prefix" {
  description = "Prefix used for HabitLoop development monitoring resources."
  type        = string
}

variable "alert_email" {
  description = "Optional email address subscribed to the alarms topic."
  type        = string
  default     = ""
}

variable "alb_arn_suffix" {
  description = "Application Load Balancer ARN suffix used for CloudWatch dimensions."
  type        = string
}

variable "target_group_arn_suffixes" {
  description = "Target group ARN suffixes keyed by service."
  type        = map(string)
}

variable "ecs_cluster_name" {
  description = "ECS cluster name used for CloudWatch dimensions."
  type        = string
}

variable "ecs_service_names" {
  description = "ECS service names keyed by workload."
  type        = map(string)
}

variable "gateway_log_group_name" {
  description = "CloudWatch log group containing nginx combined access logs."
  type        = string
}

variable "queue_names" {
  description = "SQS queue names keyed by workload and dead-letter queue."
  type        = map(string)
}

variable "lambda_function_name" {
  description = "Event normalizer Lambda function name."
  type        = string
}
