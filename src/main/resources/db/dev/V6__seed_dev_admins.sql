-- Dev only (db/dev is never loaded in production): promote the seeded users.
update users set role = 'ADMIN' where email in ('admin1@example.com', 'admin2@example.com');