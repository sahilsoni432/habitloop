variable "aws_region" {
  description = "AWS region for the development environment."
  type        = string
  default     = "ap-south-1"
}

variable "image_tag" {
  description = "Immutable image tag deployed to ECS services."
  type        = string
}

variable "service_desired_count" {
  description = "Initial desired task count for each ECS service."
  type        = number
  default     = 0
}

variable "enable_cloudfront" {
  description = "Whether to create a CloudFront distribution for the frontend."
  type        = bool
  default     = false
}

variable "alert_email" {
  description = "Optional email address subscribed to development CloudWatch alarms."
  type        = string
  default     = ""
}
