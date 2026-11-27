output "alb_security_group_id" {
  value = aws_security_group.alb.id
}

output "app_security_group_id" {
  value = aws_security_group.app.id
}

output "lambda_security_group_id" {
  value = aws_security_group.lambda.id
}

output "ecs_task_execution_role_arn" {
  value = aws_iam_role.ecs_task_execution.arn
}

output "ecs_task_execution_role_name" {
  value = aws_iam_role.ecs_task_execution.name
}

output "ecs_task_role_arns" {
  value = { for name, role in aws_iam_role.task : name => role.arn }
}

output "normalizer_lambda_role_arn" {
  value = aws_iam_role.normalizer.arn
}
