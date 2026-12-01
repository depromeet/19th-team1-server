-- 약관 동의 이력을 회원 행으로 옮긴다. 종류와 지금 버전은 코드(TermsType)가 갖는다.
-- 기존 동의 이력은 옮기지 않는다. 운영 데이터가 없고, 로컬 회원은 다음 로그인에서 다시 동의한다.
alter table member
    add column terms_agreements jsonb not null default '[]';

drop table member_terms_agreement;

-- 리프레시 토큰: 이름을 맞추고, 쓰지 않는 발급 시각을 뺀다.
alter table refresh_token rename column token_hash to token;
alter table refresh_token rename column expires_at to expired_at;
alter table refresh_token drop column created_at;
alter index uk_refresh_token_hash rename to uk_refresh_token;

-- 한 번의 로그인에서 시작된 토큰 묶음. 재발급하면 새 토큰이 같은 값을 물려받는다.
alter table refresh_token add column family_id uuid;
update refresh_token set family_id = gen_random_uuid();
alter table refresh_token alter column family_id set not null;

-- 탈퇴 · 탈취 감지 때만 쓰는 인덱스는 두지 않는다. 프리런칭 규모(회원 100명)에서는 없어도 충분하다.
drop index idx_refresh_token_member;
drop index idx_member_credential_member;
