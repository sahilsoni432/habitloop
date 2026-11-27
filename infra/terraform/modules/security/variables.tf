variable "name_prefix" {
  description = "Prefix used for security resource names."
  type        = string
  default     = "habitloop-dev"
}

variable "vpc_id" {
  description = "VPC in which security groups are created."
  type        = string
}

variable "enable_cloudfront" {
  description = "Whether ALB ingress should be restricted to CloudFront."
  type        = bool
}
