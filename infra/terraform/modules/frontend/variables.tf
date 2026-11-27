variable "name_prefix" {
  description = "Prefix used for frontend resources."
  type        = string
}

variable "alb_domain_name" {
  description = "DNS name of the application load balancer."
  type        = string
}

variable "alb_origin_verify_header_value" {
  description = "Value sent to the ALB in the X-Origin-Verify header."
  type        = string
  sensitive   = true
}

variable "enable_cloudfront" {
  description = "Whether to create CloudFront and its S3 origin access policy."
  type        = bool
}
