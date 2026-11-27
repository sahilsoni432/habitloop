module "network" {
  source = "../../modules/network"

  name_prefix = "habitloop-dev"
  vpc_cidr    = "10.20.0.0/16"
}

module "security" {
  source = "../../modules/security"

  name_prefix            = "habitloop-dev"
  vpc_id                 = module.network.vpc_id
  private_app_subnet_ids = module.network.private_app_subnet_ids
}
