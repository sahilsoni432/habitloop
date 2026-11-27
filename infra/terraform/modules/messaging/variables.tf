variable "name_prefix" {
  description = "Prefix used for messaging resource names."
  type        = string
  default     = "habitloop-dev"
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
