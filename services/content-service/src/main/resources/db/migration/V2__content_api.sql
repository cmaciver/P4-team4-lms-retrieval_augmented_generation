-- Columns the content API needs to match the P2 behaviour the frontend uses.

-- Course title (from course.events) for the outline response; DRAFT courses are now copied too.
ALTER TABLE course_ref
  ADD COLUMN title VARCHAR(200) NULL;

ALTER TABLE course_module
  ADD COLUMN description VARCHAR(1000) NULL;

-- P2 lesson types: VIDEO / DOCUMENT / LINK / TEXT
ALTER TABLE lesson
  ADD COLUMN description VARCHAR(1000) NULL,
  MODIFY COLUMN type VARCHAR(20) NOT NULL;

ALTER TABLE lesson_progress
  ADD COLUMN started_at DATETIME(6) NULL;
