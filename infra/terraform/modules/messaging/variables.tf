variable "name_prefix" {
  description = "Prefix used for messaging resource names."
  type        = string
  default     = "habitloop-dev"
}

variable "private_app_subnet_ids" {
  description = "Private application subnet IDs for the normalizer Lambda."
  type        = list(string)
}

variable "lambda_security_group_id" {
  description = "Security group ID for the normalizer Lambda."
  type        = string
}

variable "normalizer_lambda_role_arn" {
  description = "ARN of the normalizer Lambda execution role."
  type        = string
}

variable "normalizer_jar_path" {
  description = "Path to the shaded event normalizer Lambda jar."
  type        = string
  default     = null
}
