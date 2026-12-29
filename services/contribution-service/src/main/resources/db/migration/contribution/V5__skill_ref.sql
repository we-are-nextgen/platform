-- Skills a contribution may name (decided on #44, contract #46): filled from skill-service's SkillPublished and
-- SkillRetired. taxonomy_version keeps a late, older event from undoing a newer one.
create table skill_ref (
    skill_id         uuid primary key,
    retired          boolean not null,
    taxonomy_version int     not null
);
