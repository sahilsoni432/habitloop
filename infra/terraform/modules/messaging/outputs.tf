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

output "normalizer_function_name" {
  value = aws_lambda_function.normalizer.function_name
}
