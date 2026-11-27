variable "name_prefix" {
  description = "Prefix used for security resource names."
  type        = string
  default     = "habitloop-dev"
}

variable "vpc_id" {
  description = "VPC in which security groups are created."
  type        = string
}
