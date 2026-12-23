#!/bin/sh
# One schema and one login per service. MySQL runs this only when its data volume is empty,
# so after changing it: docker compose down -v && docker compose up --build
set -e

create() { # database user password
  mysql -uroot -p"$MYSQL_ROOT_PASSWORD" <<SQL
create database if not exists $1;
create user if not exists '$2'@'%' identified by '$3';
grant all on $1.* to '$2'@'%';
SQL
}

create identity_db     identity_user     "$IDENTITY_DB_PASSWORD"
create catalog_db      catalog_user      "$CATALOG_DB_PASSWORD"
create content_db      content_user      "$CONTENT_DB_PASSWORD"
create enrollment_db   enrollment_user   "$ENROLLMENT_DB_PASSWORD"
create review_db       review_user       "$REVIEW_DB_PASSWORD"
create notification_db notification_user "$NOTIFICATION_DB_PASSWORD"
