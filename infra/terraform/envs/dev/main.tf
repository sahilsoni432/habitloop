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

  name_prefix            = "habitloop-dev"
  vpc_id                 = module.network.vpc_id
  private_app_subnet_ids = module.network.private_app_subnet_ids
}

module "messaging" {
  source = "../../modules/messaging"

  name_prefix                = "habitloop-dev"
  private_app_subnet_ids     = module.network.private_app_subnet_ids
  lambda_security_group_id   = module.security.lambda_security_group_id
  normalizer_lambda_role_arn = module.security.normalizer_lambda_role_arn
}

module "execution_secret_access" {
  source = "../../modules/security/execution-secret-access"

  name_prefix                  = "habitloop-dev"
  ecs_task_execution_role_name = module.security.ecs_task_execution_role_name
  jwt_secret_arn               = module.secrets.jwt_secret_arn
  rds_master_secret_arn        = module.data.rds_master_secret_arn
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
