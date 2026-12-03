-- 하루 저장 한도(I-1). 지운 저장물도 세므로 deleted_at 조건 없이 둔다.
create index idx_saved_item_member_created_all on saved_item (member_id, created_at);
