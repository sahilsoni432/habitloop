variable "name_prefix" {
  description = "Prefix used for the inline IAM policy name."
  type        = string
}

variable "ecs_task_execution_role_name" {
  description = "Name of the ECS task execution role receiving secret read access."
  type        = string
}

variable "jwt_secret_arn" {
  description = "Exact ARN of the JWT signing secret."
  type        = string
}

variable "rds_master_secret_arn" {
  description = "Exact ARN of the RDS-managed master secret."
  type        = string
}
