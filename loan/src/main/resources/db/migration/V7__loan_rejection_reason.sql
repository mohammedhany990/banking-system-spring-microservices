alter table loans add column if not exists rejection_reason varchar(500);

update loans as loan
set rejection_reason = (
    select audit_event.reason
    from loan_audit_events as audit_event
    where audit_event.loan_id = loan.id
      and audit_event.action = 'LOAN_REJECTED'
      and audit_event.reason is not null
    order by audit_event.occurred_at desc, audit_event.id desc
    limit 1
)
where loan.status = 'REJECTED'
  and loan.rejection_reason is null
  and exists (
      select 1
      from loan_audit_events as audit_event
      where audit_event.loan_id = loan.id
        and audit_event.action = 'LOAN_REJECTED'
        and audit_event.reason is not null
  );
