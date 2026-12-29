-- Tests only: skills the API tests name on contributions, as if skill-service had published them (#46).
-- Keep in step with TestSupport.SKILL, SKILL_2 and SKILL_3.
insert into skill_ref (skill_id, retired, taxonomy_version) values
    ('00000000-0000-7000-8000-000000000001', false, 1),
    ('00000000-0000-7000-8000-000000000002', false, 1),
    ('00000000-0000-7000-8000-000000000003', false, 1);
