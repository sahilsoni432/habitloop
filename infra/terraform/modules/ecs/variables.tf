variable "name_prefix" {
  description = "Prefix used for ECS resource names."
  type        = string
}

variable "private_app_subnet_ids" {
  description = "Private application subnet IDs for ECS tasks."
  type        = list(string)
}

variable "app_security_group_id" {
  description = "Security group ID attached to ECS tasks."
  type        = string
}

variable "image_repository_urls" {
  description = "ECR repository URLs keyed by image name."
  type        = map(string)
}

variable "image_tag" {
  description = "Image tag deployed to all application workloads."
  type        = string
}

variable "service_desired_count" {
  description = "Initial desired task count for each ECS service."
  type        = number
  default     = 0
}

variable "public_origin" {
  description = "Public origin URL configured for the web application."
  type        = string
}

variable "task_execution_role_arn" {
  description = "ECS task execution role ARN."
  type        = string
}

variable "task_role_arns" {
  description = "ECS task role ARNs keyed by service role name."
  type        = map(string)
}

variable "jwt_secret_arn" {
  description = "Secrets Manager ARN containing the JWT signing secret."
  type        = string
}

variable "rds_master_secret_arn" {
  description = "Secrets Manager ARN for RDS master credentials."
  type        = string
}

variable "rds_address" {
  description = "RDS endpoint hostname."
  type        = string
}

variable "analytics_table_name" {
  description = "DynamoDB analytics table name."
  type        = string
  default     = "habitloop-analytics"
}

variable "integration_target_group_arn" {
  description = "Target group ARN for the integration service."
  type        = string
}

variable "web_target_group_arn" {
  description = "Target group ARN for the web application."
  type        = string
}
