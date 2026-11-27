variable "name_prefix" {
  description = "Prefix used for ALB resource names."
  type        = string
}

variable "vpc_id" {
  description = "VPC in which the ALB and target groups are created."
  type        = string
}

variable "public_subnet_ids" {
  description = "Public subnet IDs for the internet-facing ALB."
  type        = list(string)
}

variable "alb_security_group_id" {
  description = "Security group ID attached to the ALB."
  type        = string
}

variable "enable_cloudfront" {
  description = "Whether listener rules require the CloudFront origin header."
  type        = bool
}
