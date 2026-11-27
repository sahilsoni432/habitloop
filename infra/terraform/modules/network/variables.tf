variable "name_prefix" {
  description = "Prefix used for network resource names."
  type        = string
  default     = "habitloop-dev"
}

variable "vpc_cidr" {
  description = "CIDR block for the VPC."
  type        = string
  default     = "10.20.0.0/16"
}
