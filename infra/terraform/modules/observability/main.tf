locals {
  application_load_balancer_metrics = concat(
    [
      ["AWS/ApplicationELB", "RequestCount", "LoadBalancer", var.alb_arn_suffix, { stat = "Sum" }],
      ["AWS/ApplicationELB", "HTTPCode_Target_5XX_Count", "LoadBalancer", var.alb_arn_suffix, { stat = "Sum" }],
      ["AWS/ApplicationELB", "HTTPCode_ELB_5XX_Count", "LoadBalancer", var.alb_arn_suffix, { stat = "Sum" }],
    ],
    [
      for service, suffix in var.target_group_arn_suffixes :
      ["AWS/ApplicationELB", "TargetResponseTime", "LoadBalancer", var.alb_arn_suffix, "TargetGroup", suffix, { stat = "p95", label = "${service} p95" }]
    ],
  )

  ecs_utilization_metrics = concat(
    [for service_name in values(var.ecs_service_names) : ["AWS/ECS", "CPUUtilization", "ClusterName", var.ecs_cluster_name, "ServiceName", service_name, { stat = "Average", label = "${service_name} CPU" }]],
    [for service_name in values(var.ecs_service_names) : ["AWS/ECS", "MemoryUtilization", "ClusterName", var.ecs_cluster_name, "ServiceName", service_name, { stat = "Average", label = "${service_name} memory" }]],
  )

  ecs_task_count_metrics = concat(
    [for service_name in values(var.ecs_service_names) : ["ECS/ContainerInsights", "RunningTaskCount", "ClusterName", var.ecs_cluster_name, "ServiceName", service_name, { stat = "Average", label = "${service_name} running" }]],
    [for service_name in values(var.ecs_service_names) : ["ECS/ContainerInsights", "DesiredTaskCount", "ClusterName", var.ecs_cluster_name, "ServiceName", service_name, { stat = "Average", label = "${service_name} desired" }]],
  )

  queue_depth_metrics = [
    for queue_name in values(var.queue_names) :
    ["AWS/SQS", "ApproximateNumberOfMessagesVisible", "QueueName", queue_name, { stat = "Maximum", label = queue_name }]
  ]
}

resource "aws_sns_topic" "alerts" {
  name = "${var.name_prefix}-alerts"

  tags = {
    Name = "${var.name_prefix}-alerts"
  }
}

resource "aws_sns_topic_subscription" "alert_email" {
  count = trimspace(var.alert_email) == "" ? 0 : 1

  topic_arn = aws_sns_topic.alerts.arn
  protocol  = "email"
  endpoint  = trimspace(var.alert_email)
}

resource "aws_cloudwatch_metric_alarm" "target_latency" {
  for_each = var.target_group_arn_suffixes

  alarm_name          = "${var.name_prefix}-${each.key}-target-latency-p95"
  alarm_description   = "Target response time p95 exceeded 2 seconds in three of five one-minute periods."
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 5
  datapoints_to_alarm = 3
  threshold           = 2
  extended_statistic  = "p95"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "TargetResponseTime"
  period              = 60
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alerts.arn]

  dimensions = {
    LoadBalancer = var.alb_arn_suffix
    TargetGroup  = each.value
  }

  tags = {
    Name = "${var.name_prefix}-${each.key}-target-latency-p95"
  }
}

resource "aws_cloudwatch_metric_alarm" "alb_5xx" {
  for_each = toset(["HTTPCode_Target_5XX_Count", "HTTPCode_ELB_5XX_Count"])

  alarm_name          = "${var.name_prefix}-${lower(each.key)}"
  alarm_description   = "Application Load Balancer 5xx responses exceeded 5 in five minutes."
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 1
  threshold           = 5
  namespace           = "AWS/ApplicationELB"
  metric_name         = each.key
  statistic           = "Sum"
  period              = 300
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alerts.arn]

  dimensions = {
    LoadBalancer = var.alb_arn_suffix
  }

  tags = {
    Name = "${var.name_prefix}-${lower(each.key)}"
  }
}

resource "aws_cloudwatch_log_metric_filter" "auth_failures" {
  name           = "${var.name_prefix}-auth-failures"
  log_group_name = var.gateway_log_group_name
  pattern        = "[ip, identity, user, timestamp, request, status_code = 401, bytes, referrer, agent]"

  metric_transformation {
    name      = "AuthFailures"
    namespace = "HabitLoop"
    value     = "1"
  }
}

resource "aws_cloudwatch_metric_alarm" "auth_failures" {
  alarm_name          = "${var.name_prefix}-auth-failures"
  alarm_description   = "Gateway access logs recorded more than 20 HTTP 401 responses in five minutes."
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 1
  threshold           = 20
  namespace           = "HabitLoop"
  metric_name         = "AuthFailures"
  statistic           = "Sum"
  period              = 300
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alerts.arn]

  tags = {
    Name = "${var.name_prefix}-auth-failures"
  }
}

resource "aws_cloudwatch_metric_alarm" "queue_depth" {
  for_each = {
    activity_log_requests = var.queue_names["activity_log_requests"]
    analytics_events      = var.queue_names["analytics_events"]
  }

  alarm_name          = "${var.name_prefix}-${each.key}-queue-depth"
  alarm_description   = "Visible queue messages exceeded 50 in five minutes."
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 1
  threshold           = 50
  namespace           = "AWS/SQS"
  metric_name         = "ApproximateNumberOfMessagesVisible"
  statistic           = "Maximum"
  period              = 300
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alerts.arn]

  dimensions = {
    QueueName = each.value
  }

  tags = {
    Name = "${var.name_prefix}-${each.key}-queue-depth"
  }
}

resource "aws_cloudwatch_metric_alarm" "dead_letter_queue_depth" {
  for_each = {
    activity_log_requests_dlq = var.queue_names["activity_log_requests_dlq"]
    analytics_events_dlq      = var.queue_names["analytics_events_dlq"]
    normalizer_dlq            = var.queue_names["normalizer_dlq"]
  }

  alarm_name          = "${var.name_prefix}-${each.key}-queue-depth"
  alarm_description   = "Dead-letter queue contains at least one visible message."
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 1
  threshold           = 0
  namespace           = "AWS/SQS"
  metric_name         = "ApproximateNumberOfMessagesVisible"
  statistic           = "Maximum"
  period              = 300
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alerts.arn]

  dimensions = {
    QueueName = each.value
  }

  tags = {
    Name = "${var.name_prefix}-${each.key}-queue-depth"
  }
}

resource "aws_cloudwatch_metric_alarm" "service_tasks" {
  for_each = var.ecs_service_names

  alarm_name          = "${var.name_prefix}-${each.key}-task-count"
  alarm_description   = "Running ECS tasks were below desired tasks for a five-minute period."
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 1
  threshold           = 0
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alerts.arn]

  metric_query {
    id          = "running"
    return_data = false

    metric {
      metric_name = "RunningTaskCount"
      namespace   = "ECS/ContainerInsights"
      period      = 300
      stat        = "Average"

      dimensions = {
        ClusterName = var.ecs_cluster_name
        ServiceName = each.value
      }
    }
  }

  metric_query {
    id          = "desired"
    return_data = false

    metric {
      metric_name = "DesiredTaskCount"
      namespace   = "ECS/ContainerInsights"
      period      = 300
      stat        = "Average"

      dimensions = {
        ClusterName = var.ecs_cluster_name
        ServiceName = each.value
      }
    }
  }

  metric_query {
    id          = "underprovisioned"
    expression  = "IF(running < desired, 1, 0)"
    label       = "Running tasks below desired"
    return_data = true
  }

  tags = {
    Name = "${var.name_prefix}-${each.key}-task-count"
  }
}

resource "aws_cloudwatch_metric_alarm" "lambda_errors" {
  for_each = toset(["Errors", "Throttles"])

  alarm_name          = "${var.name_prefix}-event-normalizer-${lower(each.key)}"
  alarm_description   = "Event normalizer Lambda reported ${lower(each.key)}."
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 1
  threshold           = 0
  namespace           = "AWS/Lambda"
  metric_name         = each.key
  statistic           = "Sum"
  period              = 300
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alerts.arn]

  dimensions = {
    FunctionName = var.lambda_function_name
  }

  tags = {
    Name = "${var.name_prefix}-event-normalizer-${lower(each.key)}"
  }
}

resource "aws_cloudwatch_dashboard" "habitloop" {
  dashboard_name = var.name_prefix

  dashboard_body = jsonencode({
    widgets = [
      {
        type   = "metric"
        x      = 0
        y      = 0
        width  = 12
        height = 6
        properties = {
          title   = "ALB requests, p95 latency, and 5xx"
          view    = "timeSeries"
          region  = data.aws_region.current.name
          period  = 60
          metrics = local.application_load_balancer_metrics
        }
      },
      {
        type   = "metric"
        x      = 12
        y      = 0
        width  = 12
        height = 6
        properties = {
          title   = "ECS CPU and memory by service"
          view    = "timeSeries"
          region  = data.aws_region.current.name
          period  = 300
          metrics = local.ecs_utilization_metrics
        }
      },
      {
        type   = "metric"
        x      = 0
        y      = 6
        width  = 12
        height = 6
        properties = {
          title   = "ECS running vs desired tasks"
          view    = "timeSeries"
          region  = data.aws_region.current.name
          period  = 300
          metrics = local.ecs_task_count_metrics
        }
      },
      {
        type   = "metric"
        x      = 12
        y      = 6
        width  = 12
        height = 6
        properties = {
          title   = "SQS depth and dead-letter queues"
          view    = "timeSeries"
          region  = data.aws_region.current.name
          period  = 300
          metrics = local.queue_depth_metrics
        }
      },
      {
        type   = "metric"
        x      = 0
        y      = 12
        width  = 12
        height = 6
        properties = {
          title  = "Event normalizer Lambda"
          view   = "timeSeries"
          region = data.aws_region.current.name
          period = 300
          metrics = [
            ["AWS/Lambda", "Invocations", "FunctionName", var.lambda_function_name, { stat = "Sum" }],
            ["AWS/Lambda", "Errors", "FunctionName", var.lambda_function_name, { stat = "Sum" }],
            ["AWS/Lambda", "Duration", "FunctionName", var.lambda_function_name, { stat = "Average", yAxis = "right" }],
          ]
        }
      },
      {
        type   = "metric"
        x      = 12
        y      = 12
        width  = 12
        height = 6
        properties = {
          title  = "Gateway authentication failures"
          view   = "timeSeries"
          region = data.aws_region.current.name
          period = 300
          metrics = [
            ["HabitLoop", "AuthFailures", { stat = "Sum" }]
          ]
        }
      },
    ]
  })
}

data "aws_region" "current" {}
