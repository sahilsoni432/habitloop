provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project   = "HabitLoop"
      Env       = "dev"
      ManagedBy = "Terraform"
    }
  }
}
