update users set role = 'CUSTOMER' where role is null or btrim(role) = '';

update users set role = 'CUSTOMER'
 where lower(btrim(role)) in ('role_customer', 'customer', 'user', 'client');

update users set role = 'ADMIN'
 where lower(btrim(role)) in ('role_admin', 'admin', 'administrator');

update users set role = 'CUSTOMER'
 where role = 'ADMIN'
   and id <> (select min(id) from users where role = 'ADMIN');
