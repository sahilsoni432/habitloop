data "aws_caller_identity" "current" {}
data "aws_region" "current" {}

locals {
  account_id = data.aws_caller_identity.current.account_id
  region     = data.aws_region.current.name
  bus_arn    = "arn:aws:events:${local.region}:${local.account_id}:event-bus/habitloop-bus"
  sqs_prefix = "arn:aws:sqs:${local.region}:${local.account_id}"
  table_arn  = "arn:aws:dynamodb:${local.region}:${local.account_id}:table/habitloop-analytics"
}

data "aws_iam_policy_document" "ecs_tasks_assume_role" {
  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "ecs_task_execution" {
  name               = "${var.name_prefix}-ecs-task-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume_role.json
}

resource "aws_iam_role_policy_attachment" "ecs_task_execution" {
  role       = aws_iam_role.ecs_task_execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

locals {
  task_services = [
    "activity",
    "challenge",
    "integration",
    "analytics",
    "user",
    "recommendation",
    "web",
    "gateway",
  ]
}

resource "aws_iam_role" "task" {
  for_each = toset(local.task_services)

  name               = "${var.name_prefix}-${each.key}-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume_role.json
}

data "aws_iam_policy_document" "activity" {
  statement {
    actions   = ["events:PutEvents"]
    resources = [local.bus_arn]
  }

  statement {
    actions = [
      "sqs:ReceiveMessage",
      "sqs:DeleteMessage",
      "sqs:GetQueueUrl",
      "sqs:GetQueueAttributes",
      "sqs:ChangeMessageVisibility",
    ]
    resources = ["${local.sqs_prefix}:activity-log-requests"]
  }
}

resource "aws_iam_role_policy" "activity" {
  name   = "${var.name_prefix}-activity-task"
  role   = aws_iam_role.task["activity"].id
  policy = data.aws_iam_policy_document.activity.json
}

data "aws_iam_policy_document" "put_events" {
  statement {
    actions   = ["events:PutEvents"]
    resources = [local.bus_arn]
  }
}

resource "aws_iam_role_policy" "challenge" {
  name   = "${var.name_prefix}-challenge-task"
  role   = aws_iam_role.task["challenge"].id
  policy = data.aws_iam_policy_document.put_events.json
}

resource "aws_iam_role_policy" "integration" {
  name   = "${var.name_prefix}-integration-task"
  role   = aws_iam_role.task["integration"].id
  policy = data.aws_iam_policy_document.put_events.json
}

data "aws_iam_policy_document" "analytics" {
  statement {
    actions = [
      "sqs:ReceiveMessage",
      "sqs:DeleteMessage",
      "sqs:GetQueueUrl",
      "sqs:GetQueueAttributes",
      "sqs:ChangeMessageVisibility",
    ]
    resources = ["${local.sqs_prefix}:analytics-events"]
  }

  statement {
    actions = [
      "dynamodb:GetItem",
      "dynamodb:PutItem",
      "dynamodb:UpdateItem",
      "dynamodb:Query",
    ]
    resources = [local.table_arn]
  }
}

resource "aws_iam_role_policy" "analytics" {
  name   = "${var.name_prefix}-analytics-task"
  role   = aws_iam_role.task["analytics"].id
  policy = data.aws_iam_policy_document.analytics.json
}

data "aws_iam_policy_document" "lambda_assume_role" {
  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["lambda.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "normalizer" {
  name               = "${var.name_prefix}-normalizer-lambda"
  assume_role_policy = data.aws_iam_policy_document.lambda_assume_role.json
}

resource "aws_iam_role_policy_attachment" "normalizer_vpc" {
  role       = aws_iam_role.normalizer.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSLambdaVPCAccessExecutionRole"
}

data "aws_iam_policy_document" "normalizer" {
  statement {
    actions   = ["events:PutEvents"]
    resources = [local.bus_arn]
  }

  statement {
    actions   = ["sqs:SendMessage"]
    resources = ["${local.sqs_prefix}:normalizer-dlq"]
  }
}

resource "aws_iam_role_policy" "normalizer" {
  name   = "${var.name_prefix}-normalizer-lambda"
  role   = aws_iam_role.normalizer.id
  policy = data.aws_iam_policy_document.normalizer.json
}
