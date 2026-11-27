output "load_balancer_arn" {
  description = "ARN of the public application load balancer."
  value       = aws_lb.this.arn
}

output "load_balancer_dns_name" {
  description = "DNS name of the public application load balancer."
  value       = aws_lb.this.dns_name
}

output "integration_target_group_arn" {
  description = "ARN of the integration service target group."
  value       = aws_lb_target_group.integration.arn
}

output "web_target_group_arn" {
  description = "ARN of the web target group."
  value       = aws_lb_target_group.web.arn
}

output "origin_verify_header_value" {
  description = "Value CloudFront must send in the X-Origin-Verify header."
  value       = random_password.origin_verify.result
  sensitive   = true
}
