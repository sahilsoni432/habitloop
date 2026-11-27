variable "name_prefix" {
  description = "Prefix used for security resource names."
  type        = string
  default     = "habitloop-dev"
}

variable "vpc_id" {
  description = "VPC in which security groups are created."
  type        = string
}

variable "private_app_subnet_ids" {
  description = "Private application subnet IDs."
  type        = list(string)
}
