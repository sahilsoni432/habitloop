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

variable "public_origin" {
  description = "Public URL of the frontend origin."
  type        = string
}
