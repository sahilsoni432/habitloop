variable "name_prefix" {
  description = "Prefix used for data resource names."
  type        = string
}

variable "private_data_subnet_ids" {
  description = "Private data subnet IDs for the RDS subnet group."
  type        = list(string)
}

variable "rds_security_group_id" {
  description = "Security group ID allowed to connect to the database."
  type        = string
}
