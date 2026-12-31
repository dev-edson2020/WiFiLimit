-- Lab only. Never recycle codes within the lifetime of the disposable DB.
alter table family_private.invites add column short_tag bytea unique check (octet_length(short_tag)=32);
create function family_private.claim_short(p_device uuid,p_tag bytea) returns boolean
language plpgsql security invoker set search_path='' as $$
declare i family_private.invites%rowtype;
begin
  select * into i from family_private.invites where short_tag=p_tag;
  -- Misses consume the same authenticated device budget as bad QR tokens.
  return family_private.claim_invite(i.id,p_device,coalesce(i.digest,p_tag),true);
end $$;
revoke all on function family_private.claim_short(uuid,bytea) from public;
grant execute on function family_private.claim_short(uuid,bytea) to family_backend;
