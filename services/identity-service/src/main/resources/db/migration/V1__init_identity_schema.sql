CREATE TABLE role (
    id BINARY(16) PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE
);

CREATE TABLE `user` (
    id BINARY(16) PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE TABLE user_role (
   user_id BINARY(16) NOT NULL,
   role_id BINARY(16) NOT NULL,
   PRIMARY KEY (user_id, role_id),
   CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES `user`(id),
   CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES role(id)
);

CREATE TABLE refresh_token (
   id BINARY(16) PRIMARY KEY,
   user_id BINARY(16) NOT NULL,
   token_hash VARCHAR(255) NOT NULL UNIQUE,
   expires_at TIMESTAMP NOT NULL,
   revoked BOOLEAN NOT NULL DEFAULT FALSE,
   CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES `user`(id)
);