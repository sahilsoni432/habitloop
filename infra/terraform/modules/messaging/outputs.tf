output "event_bus_arn" {
  description = "ARN of the HabitLoop EventBridge bus."
  value       = aws_cloudwatch_event_bus.habitloop.arn
}

output "activity_log_requests_queue_url" {
  value = aws_sqs_queue.activity_log_requests.id
}

output "analytics_events_queue_url" {
  value = aws_sqs_queue.analytics_events.id
}

output "queue_names" {
  description = "SQS queue names keyed by workload."
  value = {
    activity_log_requests     = aws_sqs_queue.activity_log_requests.name
    analytics_events          = aws_sqs_queue.analytics_events.name
    activity_log_requests_dlq = aws_sqs_queue.activity_log_requests_dlq.name
    analytics_events_dlq      = aws_sqs_queue.analytics_events_dlq.name
    normalizer_dlq            = aws_sqs_queue.normalizer_dlq.name
  }
}

output "normalizer_function_name" {
  value = aws_lambda_function.normalizer.function_name
}
