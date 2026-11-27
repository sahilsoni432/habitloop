output "rds_master_secret_arn" {
  description = "ARN of the RDS-managed master user secret."
  value       = aws_db_instance.this.master_user_secret[0].secret_arn
}

output "rds_address" {
  description = "RDS endpoint hostname."
  value       = aws_db_instance.this.address
}

output "analytics_table_arn" {
  description = "ARN of the analytics DynamoDB table."
  value       = aws_dynamodb_table.analytics.arn
}
