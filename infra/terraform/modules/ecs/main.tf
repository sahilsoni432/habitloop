data "aws_region" "current" {}

locals {
  services = {
    "user-service" = {
      cpu         = 512
      memory      = 1024
      port        = 8081
      role        = "user"
      database    = "habitloop_user"
      environment = {}
    }
    "activity-service" = {
      cpu      = 512
      memory   = 1024
      port     = 8082
      role     = "activity"
      database = "habitloop_activity"
      environment = {
        ACTIVITY_LOG_REQUESTS_QUEUE = "activity-log-requests"
      }
    }
    "challenge-service" = {
      cpu      = 512
      memory   = 1024
      port     = 8083
      role     = "challenge"
      database = "habitloop_challenge"
      environment = {
        ACTIVITY_SERVICE_URL = "http://activity-service:8082"
      }
    }
    "integration-service" = {
      cpu      = 512
      memory   = 1024
      port     = 8084
      role     = "integration"
      database = "habitloop_integration"
      environment = {
        ACTIVITY_SERVICE_URL = "http://activity-service:8082"
      }
    }
    "analytics-service" = {
      cpu      = 512
      memory   = 1024
      port     = 8085
      role     = "analytics"
      database = ""
      environment = {
        ANALYTICS_EVENTS_QUEUE = "analytics-events"
        ANALYTICS_TABLE        = var.analytics_table_name
      }
    }
    "recommendation-service" = {
      cpu      = 512
      memory   = 1024
      port     = 8086
      role     = "recommendation"
      database = "habitloop_recommendation"
      environment = {
        ACTIVITY_SERVICE_URL  = "http://activity-service:8082"
        ANALYTICS_SERVICE_URL = "http://analytics-service:8085"
      }
    }
    "web" = {
      cpu      = 256
      memory   = 512
      port     = 3000
      role     = "web"
      database = ""
      environment = {
        API_BASE_URL = "http://gateway:80"
        ORIGIN       = var.public_origin
      }
    }
    "gateway" = {
      cpu         = 256
      memory      = 512
      port        = 80
      role        = "gateway"
      database    = ""
      environment = {}
    }
  }

  backend_services = toset([
    "user-service",
    "activity-service",
    "challenge-service",
    "integration-service",
    "analytics-service",
    "recommendation-service",
  ])
}

resource "aws_ecs_cluster" "this" {
  name = "${var.name_prefix}-cluster"

  setting {
    name  = "containerInsights"
    value = "enabled"
  }

  tags = {
    Name = "${var.name_prefix}-cluster"
  }
}

resource "aws_service_discovery_http_namespace" "this" {
  name        = "habitloop"
  description = "HabitLoop ECS Service Connect namespace."

  tags = {
    Name = "habitloop"
  }
}

resource "aws_cloudwatch_log_group" "service" {
  for_each = local.services

  name              = "/ecs/${var.name_prefix}/${each.key}"
  retention_in_days = 14

  tags = {
    Name = "/ecs/${var.name_prefix}/${each.key}"
  }
}

resource "aws_ecs_task_definition" "service" {
  for_each = local.services

  family                   = "${var.name_prefix}-${each.key}"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = each.value.cpu
  memory                   = each.value.memory
  execution_role_arn       = var.task_execution_role_arn
  task_role_arn            = var.task_role_arns[each.value.role]

  container_definitions = jsonencode([
    {
      name      = each.key
      image     = "${var.image_repository_urls[each.key]}:${var.image_tag}"
      essential = true
      memory    = each.value.memory
      portMappings = [
        {
          name          = each.key
          containerPort = each.value.port
          protocol      = "tcp"
          appProtocol   = "http"
        }
      ]
      environment = concat(
        contains(local.backend_services, each.key) ? [
          {
            name  = "AWS_REGION"
            value = data.aws_region.current.name
          }
        ] : [],
        each.value.database != "" ? [
          {
            name  = "DB_URL"
            value = "jdbc:postgresql://${var.rds_address}:5432/${each.value.database}"
          }
        ] : [],
        [
          {
            name  = "SERVICE_NAME"
            value = each.key
          }
        ],
        [
          for name, value in each.value.environment : {
            name  = name
            value = value
          }
        ]
      )
      secrets = contains(local.backend_services, each.key) ? [
        {
          name      = "HABITLOOP_JWT_SECRET"
          valueFrom = var.jwt_secret_arn
        },
        {
          name      = "DB_USER"
          valueFrom = "${var.rds_master_secret_arn}:username::"
        },
        {
          name      = "DB_PASSWORD"
          valueFrom = "${var.rds_master_secret_arn}:password::"
        }
      ] : []
      logConfiguration = {
        logDriver = "awslogs"
        options = {
          awslogs-group         = aws_cloudwatch_log_group.service[each.key].name
          awslogs-region        = data.aws_region.current.name
          awslogs-stream-prefix = each.key
        }
      }
    }
  ])

  tags = {
    Name = "${var.name_prefix}-${each.key}"
  }
}

resource "aws_ecs_service" "this" {
  for_each = local.services

  name                              = each.key
  cluster                           = aws_ecs_cluster.this.id
  task_definition                   = aws_ecs_task_definition.service[each.key].arn
  desired_count                     = var.service_desired_count
  launch_type                       = "FARGATE"
  health_check_grace_period_seconds = contains(["integration-service", "web"], each.key) ? 180 : null

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.private_app_subnet_ids
    security_groups  = [var.app_security_group_id]
    assign_public_ip = false
  }

  service_connect_configuration {
    enabled   = true
    namespace = aws_service_discovery_http_namespace.this.arn

    service {
      discovery_name = each.key
      port_name      = each.key

      client_alias {
        dns_name = each.key
        port     = each.value.port
      }
    }
  }

  dynamic "load_balancer" {
    for_each = each.key == "integration-service" ? [var.integration_target_group_arn] : each.key == "web" ? [var.web_target_group_arn] : []

    content {
      target_group_arn = load_balancer.value
      container_name   = each.key
      container_port   = each.value.port
    }
  }

  depends_on = [aws_cloudwatch_log_group.service]

  lifecycle {
    ignore_changes = [desired_count]
  }

  tags = {
    Name = "${var.name_prefix}-${each.key}"
  }
}

resource "aws_appautoscaling_target" "service" {
  for_each = aws_ecs_service.this

  max_capacity       = 3
  min_capacity       = var.service_desired_count
  resource_id        = "service/${aws_ecs_cluster.this.name}/${each.value.name}"
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}

resource "aws_appautoscaling_policy" "cpu" {
  for_each = aws_ecs_service.this

  name               = "${var.name_prefix}-${each.key}-cpu"
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.service[each.key].resource_id
  scalable_dimension = aws_appautoscaling_target.service[each.key].scalable_dimension
  service_namespace  = aws_appautoscaling_target.service[each.key].service_namespace

  target_tracking_scaling_policy_configuration {
    target_value       = 60
    scale_in_cooldown  = 60
    scale_out_cooldown = 60

    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
  }
}

resource "aws_cloudwatch_log_group" "db_init" {
  name              = "/ecs/${var.name_prefix}/db-init"
  retention_in_days = 14

  tags = {
    Name = "/ecs/${var.name_prefix}/db-init"
  }
}

resource "aws_ecs_task_definition" "db_init" {
  family                   = "${var.name_prefix}-db-init"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 256
  memory                   = 512
  execution_role_arn       = var.task_execution_role_arn

  container_definitions = jsonencode([
    {
      name       = "db-init"
      image      = "postgres:16-alpine"
      essential  = true
      entryPoint = ["sh", "-c"]
      command = [
        "set -eu; for db in habitloop_user habitloop_activity habitloop_challenge habitloop_integration habitloop_recommendation; do exists=$(psql --tuples-only --no-align --dbname=postgres --command=\"SELECT 1 FROM pg_database WHERE datname='$db'\"); if [ \"$exists\" != \"1\" ]; then createdb \"$db\"; fi; done"
      ]
      environment = [
        {
          name  = "SERVICE_NAME"
          value = "db-init"
        },
        {
          name  = "PGHOST"
          value = var.rds_address
        },
        {
          name  = "PGPORT"
          value = "5432"
        }
      ]
      secrets = [
        {
          name      = "PGUSER"
          valueFrom = "${var.rds_master_secret_arn}:username::"
        },
        {
          name      = "PGPASSWORD"
          valueFrom = "${var.rds_master_secret_arn}:password::"
        }
      ]
      logConfiguration = {
        logDriver = "awslogs"
        options = {
          awslogs-group         = aws_cloudwatch_log_group.db_init.name
          awslogs-region        = data.aws_region.current.name
          awslogs-stream-prefix = "db-init"
        }
      }
    }
  ])

  tags = {
    Name = "${var.name_prefix}-db-init"
  }
}
