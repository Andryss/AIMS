--liquibase formatted sql

--changeset aims:grant-notification-read-to-all-roles
insert into role_permission (role_id, permission_id)
select r.id, p.id
from role r cross join permission p
where p.code = 'NOTIFICATION_READ'
on conflict (role_id, permission_id) do nothing;
