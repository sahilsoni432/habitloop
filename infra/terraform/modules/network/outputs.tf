output "vpc_id" {
  value = aws_vpc.this.id
}

output "vpc_cidr" {
  value = aws_vpc.this.cidr_block
}

output "public_subnet_ids" {
  value = aws_subnet.public[*].id
}

output "private_app_subnet_ids" {
  value = aws_subnet.private_app[*].id
}

output "private_data_subnet_ids" {
  value = aws_subnet.private_data[*].id
}

output "public_subnet_cidrs" {
  value = local.public_subnet_cidrs
}

output "private_app_subnet_cidrs" {
  value = local.private_app_subnet_cidrs
}

output "availability_zones" {
  value = local.azs
}
