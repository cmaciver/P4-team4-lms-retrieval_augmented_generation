alter table course_enrollment drop check ck_course_enrollment_status;
alter table course_enrollment add constraint ck_course_enrollment_status
    check (status in ('ACTIVE', 'COMPLETED', 'CANCELLED'));
