-- 채팅 테이블 이름 정리, 채팅 · 저장물 컬럼 추가, 리프레시 토큰 컬럼 이름 되돌리기.
-- 테이블 이름이 바뀌어 옛 버전 앱은 동작하지 않는다. 앱을 멈추고 배포한다.

-- 1) 채팅 테이블과 가리키는 컬럼의 이름
alter table conversation       rename to chat;
alter table message            rename to chat_message;
alter table message_saved_item rename to chat_message_reference;

alter table chat_message           rename column conversation_id to chat_id;
alter table chat_message_reference rename column message_id      to chat_message_id;
alter table llm_usage              rename column message_id      to chat_message_id;

-- 테이블 이름을 바꿔도 PK · 인덱스 · identity 시퀀스는 옛 이름으로 남는다. 새 테이블 이름에 맞춘다.
alter table chat                   rename constraint conversation_pkey       to chat_pkey;
alter table chat_message           rename constraint message_pkey            to chat_message_pkey;
alter table chat_message_reference rename constraint message_saved_item_pkey to chat_message_reference_pkey;
alter index idx_conversation_member  rename to idx_chat_member;
alter index idx_message_conversation rename to idx_chat_message_chat;
alter sequence conversation_id_seq rename to chat_id_seq;
alter sequence message_id_seq      rename to chat_message_id_seq;

-- 2) 대화: 살아 있는 대화는 회원당 하나. 회원 인덱스는 남긴다(지운 대화의 메시지도 하루 질문 수에 센다).
create unique index uk_chat_member_active on chat (member_id) where deleted_at is null;

-- 3) 메시지: 실패 사유, 시도 번호, 상태가 마지막으로 바뀐 시각
alter table chat_message
    add column fail_code  varchar(30),
    add column attempt    int not null default 0,
    add column updated_at timestamptz;
update chat_message set updated_at = created_at;
alter table chat_message alter column updated_at set not null;

-- 대화마다 만드는 중인 답변은 하나.
create unique index uk_chat_message_generating
    on chat_message (chat_id) where status = 'GENERATING';

-- 4) 답변의 관련 저장물: 답변을 만드는 데 실제로 썼으면 true. false 는 화면에서 "관련 자료".
alter table chat_message_reference
    add column cited boolean not null default false;

-- 5) 저장물: 확인 · 북마크 · 유튜브 시작 시점. 카테고리 필터가 보류라 그 인덱스는 뺀다.
alter table saved_item
    add column confirmed_at        timestamptz,
    add column bookmarked_at       timestamptz,
    add column video_start_seconds int;
drop index idx_saved_item_member_category;

-- 6) 검색 벡터: 어느 버전의 저장물로 만들었는지. 더 새 버전일 때만 덮어쓴다.
alter table saved_item_embedding add column saved_item_version bigint;
update saved_item_embedding e
   set saved_item_version = coalesce((select s.version from saved_item s where s.id = e.saved_item_id), 0);
alter table saved_item_embedding alter column saved_item_version set not null;

-- 대기 중인 임베딩 작업은 저장물당 하나. 실행 중인 것은 묶지 않는다(실행할 때 최신 저장물을 읽는다).
create unique index uk_processing_job_pending_embed
    on processing_job (saved_item_id)
    where job_type = 'EMBED' and status in ('PENDING', 'QUEUED');

-- 7) 리프레시 토큰: V8에서 바꾼 이름을 되돌린다.
alter table refresh_token rename column token      to token_hash;
alter table refresh_token rename column expired_at to expires_at;
alter index uk_refresh_token rename to uk_refresh_token_hash;

-- 8) 쓰지 않는 테이블
drop table member_interest_category;
