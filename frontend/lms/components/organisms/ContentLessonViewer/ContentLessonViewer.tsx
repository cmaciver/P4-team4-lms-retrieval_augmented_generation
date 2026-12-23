import type { Lesson } from "@/features/types/content.types";
import { Button } from "@/components/atoms/Button/Button";
import { ContentLessonTypeIcon } from "@/components/atoms/ContentLessonTypeIcon/ContentLessonTypeIcon";
import styles from "./ContentLessonViewer.module.css";

/*
 * ORGANISM: ContentLessonViewer — the main body of the lesson.
 * What it shows depends on lesson.type, using a `switch` (like Java's).
 * Each case returns different HTML for that kind of lesson.
 */

// "https://www.youtube.com/watch?v=ID" or "https://youtu.be/ID" -> the embeddable player URL
export function youTubeEmbedUrl(url: string): string | null {
  const match = url.match(/(?:youtube\.com\/(?:watch\?v=|embed\/)|youtu\.be\/)([\w-]{11})/);
  return match ? `https://www.youtube-nocookie.com/embed/${match[1]}` : null;
}

export function ContentLessonViewer({ lesson, courseId }: { lesson: Lesson; courseId: string }) {
  switch (lesson.type) {
    case "video": {
      if (!lesson.url) {
        return <div className={styles.video}>This video hasn&apos;t been added yet.</div>;
      }
      const embed = youTubeEmbedUrl(lesson.url);
      return (
        <div className={styles.player}>
          {embed ? (
            <iframe
              src={embed}
              title={lesson.title}
              allow="accelerometer; encrypted-media; gyroscope; picture-in-picture; fullscreen"
              referrerPolicy="strict-origin-when-cross-origin"
              allowFullScreen
            />
          ) : (
            <video src={lesson.url} controls preload="metadata">
              Your browser can&apos;t play this video. <a href={lesson.url}>Download it</a> instead.
            </video>
          )}
        </div>
      );
    }

    case "reading":
      return (
        <article className={styles.reading}>
          {/* split the text on blank lines -> one <p> per paragraph */}
          {(lesson.body ?? "No content yet.").split("\n\n").map((paragraph, i) => (
            <p key={i}>{paragraph}</p>
          ))}
        </article>
      );

    case "document":
    case "link": {
      const isLink = lesson.type === "link";
      return (
        <div className={styles.documentWrap}>
          <div className={styles.resource}>
            <ContentLessonTypeIcon type={lesson.type} />
            <div className={styles.resourceText}>
              <strong>{isLink ? "External resource" : "Document"}</strong>
              <span>
                {isLink ? "Opens in a new tab." : "Read it below or open it in a new tab, then mark this lesson complete."}
              </span>
            </div>
            <Button variant="primary" href={lesson.url ?? "#"} newTab>
              {isLink ? "Open link ↗" : "Open document ↗"}
            </Button>
          </div>
          {!isLink && lesson.url && <iframe className={styles.pdf} src={lesson.url} title={lesson.title} />}
        </div>
      );
    }

    case "assessment":
      return (
        <div className={styles.resource}>
          <ContentLessonTypeIcon type="assessment" />
          <div className={styles.resourceText}>
            <strong>Assessment</strong>
            <span>{lesson.details}</span>
          </div>
          <Button variant="primary" href={lesson.href ?? `/courses/${courseId}/assessments`}>
            Start assessment
          </Button>
        </div>
      );
  }
}
