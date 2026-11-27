output "distribution_domain_name" {
  description = "CloudFront distribution domain name."
  value       = var.enable_cloudfront ? aws_cloudfront_distribution.frontend[0].domain_name : null
}

output "distribution_id" {
  description = "CloudFront distribution ID."
  value       = var.enable_cloudfront ? aws_cloudfront_distribution.frontend[0].id : null
}

output "bucket_name" {
  description = "S3 bucket containing the frontend client assets."
  value       = aws_s3_bucket.frontend.bucket
}
