#!/bin/sh
# Creates the two application roles and the database on the first start of the local PostgreSQL container.
#   app_migrator: owns the schema and runs Flyway. Cannot create roles or databases.
#   app_runtime : used by the running application. Owns nothing, no superuser, no BYPASSRLS, so
#                 Row-Level Security always applies to it (ADR-0002, ADR-0008).
# Passwords come from environment variables set by docker-compose from the git-ignored .env file.
# Table privileges for app_runtime are granted by the Flyway migrations, table by table.
set -eu

: "${CRM_DB_NAME:?CRM_DB_NAME is required}"
: "${CRM_DB_MIGRATOR_PASSWORD:?CRM_DB_MIGRATOR_PASSWORD is required}"
: "${CRM_DB_RUNTIME_PASSWORD:?CRM_DB_RUNTIME_PASSWORD is required}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v database_name="$CRM_DB_NAME" \
    -v migrator_password="$CRM_DB_MIGRATOR_PASSWORD" \
    -v runtime_password="$CRM_DB_RUNTIME_PASSWORD" <<'SQL'
CREATE ROLE app_migrator LOGIN PASSWORD :'migrator_password'
    NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE app_runtime LOGIN PASSWORD :'runtime_password'
    NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE DATABASE :"database_name" OWNER app_migrator;
REVOKE ALL ON DATABASE :"database_name" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"database_name" TO app_runtime;
SQL
