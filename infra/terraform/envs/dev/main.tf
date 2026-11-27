module "network" {
  source = "../../modules/network"

  name_prefix = "habitloop-dev"
  vpc_cidr    = "10.20.0.0/16"
}

module "ecr" {
  source = "../../modules/ecr"
}

module "secrets" {
  source = "../../modules/secrets"
}

module "data" {
  source = "../../modules/data"

  name_prefix             = "habitloop-dev"
  private_data_subnet_ids = module.network.private_data_subnet_ids
  rds_security_group_id   = aws_security_group.rds.id
}

module "security" {
  source = "../../modules/security"

  name_prefix       = "habitloop-dev"
  vpc_id            = module.network.vpc_id
  enable_cloudfront = var.enable_cloudfront
}

module "messaging" {
  source = "../../modules/messaging"

  name_prefix                = "habitloop-dev"
  normalizer_lambda_role_arn = module.security.normalizer_lambda_role_arn
}

module "execution_secret_access" {
  source = "../../modules/security/execution-secret-access"

  name_prefix                  = "habitloop-dev"
  ecs_task_execution_role_name = module.security.ecs_task_execution_role_name
  jwt_secret_arn               = module.secrets.jwt_secret_arn
  rds_master_secret_arn        = module.data.rds_master_secret_arn
}

module "alb" {
  source = "../../modules/alb"

  name_prefix           = "habitloop-dev"
  vpc_id                = module.network.vpc_id
  public_subnet_ids     = module.network.public_subnet_ids
  alb_security_group_id = module.security.alb_security_group_id
  enable_cloudfront     = var.enable_cloudfront
}

module "frontend" {
  source = "../../modules/frontend"

  name_prefix                    = "habitloop-dev"
  alb_domain_name                = module.alb.load_balancer_dns_name
  alb_origin_verify_header_value = module.alb.origin_verify_header_value
  enable_cloudfront              = var.enable_cloudfront
}

module "ecs" {
  source = "../../modules/ecs"

  name_prefix                  = "habitloop-dev"
  private_app_subnet_ids       = module.network.private_app_subnet_ids
  app_security_group_id        = module.security.app_security_group_id
  image_repository_urls        = module.ecr.repository_urls
  image_tag                    = var.image_tag
  service_desired_count        = var.service_desired_count
  public_origin                = var.enable_cloudfront ? "https://${module.frontend.distribution_domain_name}" : "http://${module.alb.load_balancer_dns_name}"
  task_execution_role_arn      = module.security.ecs_task_execution_role_arn
  task_role_arns               = module.security.ecs_task_role_arns
  jwt_secret_arn               = module.secrets.jwt_secret_arn
  rds_master_secret_arn        = module.data.rds_master_secret_arn
  rds_address                  = module.data.rds_address
  integration_target_group_arn = module.alb.integration_target_group_arn
  web_target_group_arn         = module.alb.web_target_group_arn
}

module "observability" {
  source = "../../modules/observability"

  name_prefix               = "habitloop-dev"
  alert_email               = var.alert_email
  alb_arn_suffix            = module.alb.load_balancer_arn_suffix
  target_group_arn_suffixes = module.alb.target_group_arn_suffixes
  ecs_cluster_name          = module.ecs.cluster_name
  ecs_service_names         = module.ecs.service_names
  gateway_log_group_name    = module.ecs.service_log_group_names["gateway"]
  queue_names               = module.messaging.queue_names
  lambda_function_name      = module.messaging.normalizer_function_name
}

resource "aws_security_group" "rds" {
  name        = "habitloop-dev-rds-sg"
  description = "Postgres ingress from application services"
  vpc_id      = module.network.vpc_id

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "habitloop-dev-rds-sg"
  }
}

resource "aws_vpc_security_group_ingress_rule" "rds_from_app" {
  description                  = "Postgres from application services"
  security_group_id            = aws_security_group.rds.id
  referenced_security_group_id = module.security.app_security_group_id
  from_port                    = 5432
  to_port                      = 5432
  ip_protocol                  = "tcp"
}
