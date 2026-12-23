-- same status names as enrollment-assessment-service
alter table course_enrollment drop check ck_course_enrollment_status;
update course_enrollment set status = 'CONFIRMED' where status = 'ACTIVE';
update course_enrollment set status = 'REJECTED' where status = 'CANCELLED';
alter table course_enrollment add constraint ck_course_enrollment_status
    check (status in ('CONFIRMED', 'COMPLETED', 'REJECTED'));
