-- Why repo-integration-service could not read an evidence item at its last fetch (decided on #23); null once read.
alter table evidence add column unavailable_reason varchar(40);
