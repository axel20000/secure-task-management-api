-- Single role per user, stored as text (matches the Role enum names).
alter table users add column role varchar(20) default 'USER' not null;
alter table users add constraint ck_users_role check (role in ('USER', 'ADMIN'));