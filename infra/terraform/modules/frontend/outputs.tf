output "distribution_domain_name" {
  description = "CloudFront distribution domain name."
  value       = aws_cloudfront_distribution.frontend.domain_name
}

output "distribution_id" {
  description = "CloudFront distribution ID."
  value       = aws_cloudfront_distribution.frontend.id
}

output "bucket_name" {
  description = "S3 bucket containing the frontend client assets."
  value       = aws_s3_bucket.frontend.bucket
}
