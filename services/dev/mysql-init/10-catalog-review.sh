#!/bin/sh
# M2 M5 and M3 schemas and users
mysql -uroot -p"$MYSQL_ROOT_PASSWORD" <<SQL
create database if not exists catalog_db;
create user if not exists 'catalog_user'@'%' identified by '${CATALOG_DB_PASSWORD:-catalog_pass}';
grant all on catalog_db.* to 'catalog_user'@'%';

create database if not exists review_db;
create user if not exists 'review_user'@'%' identified by '${REVIEW_DB_PASSWORD:-review_pass}';
grant all on review_db.* to 'review_user'@'%';

create database if not exists content_db;
create user if not exists 'content'@'%' identified by '${CONTENT_DB_PASSWORD:-content}';
grant all on content_db.* to 'content'@'%';
SQL
