data "aws_region" "current" {}

locals {
  normalizer_jar_path = coalesce(
    var.normalizer_jar_path,
    "${path.module}/../../../../lambdas/event-normalizer/target/event-normalizer-1.0.0-SNAPSHOT-shaded.jar"
  )
}

resource "aws_cloudwatch_event_bus" "habitloop" {
  name = "habitloop-bus"

  tags = {
    Name = "habitloop-bus"
  }
}

resource "aws_sqs_queue" "activity_log_requests_dlq" {
  name                       = "activity-log-requests-dlq"
  visibility_timeout_seconds = 60
  kms_master_key_id          = "alias/aws/sqs"

  tags = {
    Name = "activity-log-requests-dlq"
  }
}

resource "aws_sqs_queue" "activity_log_requests" {
  name                       = "activity-log-requests"
  visibility_timeout_seconds = 60
  kms_master_key_id          = "alias/aws/sqs"
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.activity_log_requests_dlq.arn
    maxReceiveCount     = 5
  })

  tags = {
    Name = "activity-log-requests"
  }
}

resource "aws_sqs_queue" "analytics_events_dlq" {
  name                       = "analytics-events-dlq"
  visibility_timeout_seconds = 60
  kms_master_key_id          = "alias/aws/sqs"

  tags = {
    Name = "analytics-events-dlq"
  }
}

resource "aws_sqs_queue" "analytics_events" {
  name                       = "analytics-events"
  visibility_timeout_seconds = 60
  kms_master_key_id          = "alias/aws/sqs"
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.analytics_events_dlq.arn
    maxReceiveCount     = 5
  })

  tags = {
    Name = "analytics-events"
  }
}

resource "aws_sqs_queue" "normalizer_dlq" {
  name                       = "normalizer-dlq"
  visibility_timeout_seconds = 60
  kms_master_key_id          = "alias/aws/sqs"

  tags = {
    Name = "normalizer-dlq"
  }
}

data "aws_iam_policy_document" "normalizer_dlq" {
  statement {
    sid       = "AllowEventBridgeDeviceEventsDLQ"
    effect    = "Allow"
    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.normalizer_dlq.arn]

    principals {
      type        = "Service"
      identifiers = ["events.amazonaws.com"]
    }

    condition {
      test     = "ArnEquals"
      variable = "aws:SourceArn"
      values   = [aws_cloudwatch_event_rule.device_events_to_normalizer.arn]
    }
  }
}

resource "aws_sqs_queue_policy" "normalizer_dlq" {
  queue_url = aws_sqs_queue.normalizer_dlq.id
  policy    = data.aws_iam_policy_document.normalizer_dlq.json
}

resource "aws_cloudwatch_event_rule" "device_events_to_normalizer" {
  name           = "device-events-to-normalizer"
  event_bus_name = aws_cloudwatch_event_bus.habitloop.name
  state          = "ENABLED"
  event_pattern = jsonencode({
    source      = ["habitloop.integration"]
    detail-type = ["DeviceEventReceived"]
  })

  tags = {
    Name = "device-events-to-normalizer"
  }
}

resource "aws_cloudwatch_event_rule" "activity_requests" {
  name           = "activity-requests-to-activity"
  event_bus_name = aws_cloudwatch_event_bus.habitloop.name
  state          = "ENABLED"
  event_pattern = jsonencode({
    source      = ["habitloop.event-normalizer"]
    detail-type = ["ActivityLogRequested"]
  })

  tags = {
    Name = "activity-requests-to-activity"
  }
}

resource "aws_cloudwatch_event_rule" "activity_logged" {
  name           = "activity-logged-to-analytics"
  event_bus_name = aws_cloudwatch_event_bus.habitloop.name
  state          = "ENABLED"
  event_pattern = jsonencode({
    source      = ["habitloop.activity"]
    detail-type = ["ActivityLogged"]
  })

  tags = {
    Name = "activity-logged-to-analytics"
  }
}

resource "aws_cloudwatch_event_rule" "challenge_changes" {
  name           = "challenge-changes-to-analytics"
  event_bus_name = aws_cloudwatch_event_bus.habitloop.name
  state          = "ENABLED"
  event_pattern = jsonencode({
    source      = ["habitloop.challenge"]
    detail-type = ["ChallengeJoined", "ChallengeLeft"]
  })

  tags = {
    Name = "challenge-changes-to-analytics"
  }
}

data "aws_iam_policy_document" "activity_log_requests" {
  statement {
    sid       = "AllowEventBridgeActivityRequests"
    effect    = "Allow"
    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.activity_log_requests.arn]

    principals {
      type        = "Service"
      identifiers = ["events.amazonaws.com"]
    }

    condition {
      test     = "ArnEquals"
      variable = "aws:SourceArn"
      values   = [aws_cloudwatch_event_rule.activity_requests.arn]
    }
  }
}

resource "aws_sqs_queue_policy" "activity_log_requests" {
  queue_url = aws_sqs_queue.activity_log_requests.id
  policy    = data.aws_iam_policy_document.activity_log_requests.json
}

data "aws_iam_policy_document" "analytics_events" {
  statement {
    sid       = "AllowEventBridgeActivityLogged"
    effect    = "Allow"
    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.analytics_events.arn]

    principals {
      type        = "Service"
      identifiers = ["events.amazonaws.com"]
    }

    condition {
      test     = "ArnEquals"
      variable = "aws:SourceArn"
      values   = [aws_cloudwatch_event_rule.activity_logged.arn]
    }
  }

  statement {
    sid       = "AllowEventBridgeChallengeChanges"
    effect    = "Allow"
    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.analytics_events.arn]

    principals {
      type        = "Service"
      identifiers = ["events.amazonaws.com"]
    }

    condition {
      test     = "ArnEquals"
      variable = "aws:SourceArn"
      values   = [aws_cloudwatch_event_rule.challenge_changes.arn]
    }
  }
}

resource "aws_sqs_queue_policy" "analytics_events" {
  queue_url = aws_sqs_queue.analytics_events.id
  policy    = data.aws_iam_policy_document.analytics_events.json
}

resource "aws_cloudwatch_event_target" "activity_requests" {
  event_bus_name = aws_cloudwatch_event_bus.habitloop.name
  rule           = aws_cloudwatch_event_rule.activity_requests.name
  arn            = aws_sqs_queue.activity_log_requests.arn
}

resource "aws_cloudwatch_event_target" "activity_logged" {
  event_bus_name = aws_cloudwatch_event_bus.habitloop.name
  rule           = aws_cloudwatch_event_rule.activity_logged.name
  arn            = aws_sqs_queue.analytics_events.arn
}

resource "aws_cloudwatch_event_target" "challenge_changes" {
  event_bus_name = aws_cloudwatch_event_bus.habitloop.name
  rule           = aws_cloudwatch_event_rule.challenge_changes.name
  arn            = aws_sqs_queue.analytics_events.arn
}

resource "aws_cloudwatch_log_group" "normalizer" {
  name              = "/aws/lambda/habitloop-dev-event-normalizer"
  retention_in_days = 14

  tags = {
    Name = "habitloop-dev-event-normalizer"
  }
}

resource "aws_lambda_function" "normalizer" {
  function_name    = "habitloop-dev-event-normalizer"
  role             = var.normalizer_lambda_role_arn
  handler          = "com.habitloop.normalizer.LambdaHandler::handleRequest"
  runtime          = "java21"
  filename         = local.normalizer_jar_path
  source_code_hash = filebase64sha256(local.normalizer_jar_path)
  memory_size      = 512
  timeout          = 30

  vpc_config {
    subnet_ids         = var.private_app_subnet_ids
    security_group_ids = [var.lambda_security_group_id]
  }

  environment {
    variables = {
      EVENT_BUS_NAME = aws_cloudwatch_event_bus.habitloop.name
    }
  }

  depends_on = [aws_cloudwatch_log_group.normalizer]

  tags = {
    Name = "habitloop-dev-event-normalizer"
  }
}

resource "aws_lambda_permission" "device_events_rule" {
  statement_id  = "AllowEventBridgeDeviceEvents"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.normalizer.function_name
  principal     = "events.amazonaws.com"
  source_arn    = aws_cloudwatch_event_rule.device_events_to_normalizer.arn
}

resource "aws_cloudwatch_event_target" "device_events_to_normalizer" {
  event_bus_name = aws_cloudwatch_event_bus.habitloop.name
  rule           = aws_cloudwatch_event_rule.device_events_to_normalizer.name
  arn            = aws_lambda_function.normalizer.arn

  retry_policy {
    maximum_retry_attempts = 2
  }

  dead_letter_config {
    arn = aws_sqs_queue.normalizer_dlq.arn
  }

  depends_on = [
    aws_lambda_permission.device_events_rule,
    aws_sqs_queue_policy.normalizer_dlq,
  ]
}

resource "aws_lambda_function_event_invoke_config" "normalizer" {
  function_name          = aws_lambda_function.normalizer.function_name
  maximum_retry_attempts = 2

  destination_config {
    on_failure {
      destination = aws_sqs_queue.normalizer_dlq.arn
    }
  }
}
