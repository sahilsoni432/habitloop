data "aws_iam_policy_document" "this" {
  statement {
    actions = ["secretsmanager:GetSecretValue"]
    resources = [
      var.jwt_secret_arn,
      var.rds_master_secret_arn,
    ]
  }
}

resource "aws_iam_role_policy" "this" {
  name   = "${var.name_prefix}-ecs-task-execution-secrets"
  role   = var.ecs_task_execution_role_name
  policy = data.aws_iam_policy_document.this.json
}
