"use client";

import { useState } from "react";
import type { AssessmentDetail, AssessmentSaveRequest } from "@/features/types/api.types";
import { errorMessage } from "@/features/services/api.client";
import { draftQuestions } from "@/features/services/assessment.service";
import { FormField } from "@/components/molecules/FormField/FormField";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./AssessmentBuilder.module.css";

/*
 * ORGANISM: AssessmentBuilder (M4) — a trainer writes a multiple-choice quiz:
 * title, which module it ends, pass mark, and questions with one correct option each.
 */
type OptionDraft = { key: string; text: string; correct: boolean };
type QuestionDraft = { key: string; text: string; options: OptionDraft[] };

const newKey = () => Math.random().toString(36).slice(2);
const blankQuestion = (): QuestionDraft => ({
  key: newKey(),
  text: "",
  options: [
    { key: newKey(), text: "", correct: true },
    { key: newKey(), text: "", correct: false },
    { key: newKey(), text: "", correct: false },
  ],
});

export function validateAssessment(title: string, passScore: string, questions: QuestionDraft[]): string[] {
  const problems: string[] = [];
  if (!title.trim()) problems.push("Give the assessment a title.");
  const pass = Number(passScore);
  if (!/^\d+$/.test(passScore) || pass < 0 || pass > 100) problems.push("The pass mark must be a whole number from 0 to 100.");
  if (questions.length === 0) problems.push("Add at least one question.");
  questions.forEach((q, i) => {
    if (!q.text.trim()) problems.push(`Question ${i + 1} needs text.`);
    if (q.options.filter((o) => o.text.trim()).length < 2) problems.push(`Question ${i + 1} needs at least two options.`);
    if (q.options.filter((o) => o.correct).length !== 1) problems.push(`Question ${i + 1} needs exactly one correct option.`);
    if (q.options.some((o) => o.correct && !o.text.trim())) problems.push(`Question ${i + 1}: the correct option is empty.`);
  });
  return problems;
}

type Props = {
  modules: { moduleId: number; title: string }[];
  lessons?: { lessonId: number; title: string }[];
  existing?: AssessmentDetail;
  onSave: (req: AssessmentSaveRequest) => Promise<void>;
  onCancel: () => void;
};

export function AssessmentBuilder({ modules, lessons = [], existing, onSave, onCancel }: Props) {
  const [title, setTitle] = useState(existing?.title ?? "");
  const [description, setDescription] = useState(existing?.description ?? "");
  const [moduleId, setModuleId] = useState<number | "">(existing?.moduleId ?? modules.at(-1)?.moduleId ?? "");
  const [passScore, setPassScore] = useState(String(existing?.passScore ?? 60));
  const [published, setPublished] = useState(existing ? existing.status === "PUBLISHED" : true);
  const [questions, setQuestions] = useState<QuestionDraft[]>(
    existing
      ? existing.questions.map((q) => ({
          key: newKey(),
          text: q.text,
          options: q.options.map((o) => ({ key: newKey(), text: o.text, correct: !!o.correct })),
        }))
      : [blankQuestion()],
  );
  const [problems, setProblems] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);
  const [draftLesson, setDraftLesson] = useState<number | "">(lessons[0]?.lessonId ?? "");
  const [draftCount, setDraftCount] = useState("3");
  const canDraft = existing?.status === "DRAFT" && lessons.length > 0;

  async function handleDraft() {
    if (!existing || draftLesson === "") return;
    setBusy(true);
    setProblems([]);
    try {
      const updated = await draftQuestions(existing.assessmentId, draftLesson, Number(draftCount) || 3);
      setQuestions(
        updated.questions.map((q) => ({
          key: newKey(),
          text: q.text,
          options: q.options.map((o) => ({ key: newKey(), text: o.text, correct: !!o.correct })),
        })),
      );
    } catch (err) {
      setProblems([errorMessage(err)]);
    } finally {
      setBusy(false);
    }
  }

  const editQuestion = (key: string, change: (q: QuestionDraft) => QuestionDraft) =>
    setQuestions((qs) => qs.map((q) => (q.key === key ? change(q) : q)));

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const found = validateAssessment(title, passScore, questions);
    setProblems(found);
    if (found.length) return;
    setBusy(true);
    try {
      await onSave({
        assessmentId: existing?.assessmentId,
        moduleId: moduleId === "" ? undefined : moduleId,
        title: title.trim(),
        description: description.trim() || undefined,
        passScore: Number(passScore),
        published,
        questions: questions.map((q) => ({
          text: q.text.trim(),
          options: q.options.filter((o) => o.text.trim()).map((o) => ({ text: o.text.trim(), correct: o.correct })),
        })),
      });
    } catch (err) {
      setProblems([errorMessage(err)]);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      <section className={styles.card}>
        <FormField label="Title" htmlFor="a-title" required>
          <input id="a-title" type="text" value={title} onChange={(e) => setTitle(e.target.value)} />
        </FormField>
        <div className={styles.row}>
          <FormField label="End of module" htmlFor="a-module">
            <select id="a-module" value={moduleId} onChange={(e) => setModuleId(e.target.value ? Number(e.target.value) : "")}>
              {modules.map((m) => (
                <option key={m.moduleId} value={m.moduleId}>
                  {m.title}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Pass mark (%)" htmlFor="a-pass" required>
            <input id="a-pass" type="number" min={0} max={100} value={passScore} onChange={(e) => setPassScore(e.target.value)} />
          </FormField>
        </div>
        <FormField label="Description" htmlFor="a-desc" hint="Optional. Tell learners what it covers.">
          <textarea id="a-desc" rows={2} value={description} onChange={(e) => setDescription(e.target.value)} />
        </FormField>
        <label className={styles.check}>
          <input type="checkbox" checked={published} onChange={(e) => setPublished(e.target.checked)} />
          Published (learners can take it)
        </label>
      </section>

      {canDraft && (
        <section className={styles.card}>
          <div className={styles.row}>
            <FormField label="Draft questions from a lesson" htmlFor="a-ai-lesson" hint="AI drafts are added below. Check them before you publish.">
              <select id="a-ai-lesson" value={draftLesson} onChange={(e) => setDraftLesson(e.target.value ? Number(e.target.value) : "")}>
                {lessons.map((l) => (
                  <option key={l.lessonId} value={l.lessonId}>
                    {l.title}
                  </option>
                ))}
              </select>
            </FormField>
            <FormField label="How many" htmlFor="a-ai-count">
              <input id="a-ai-count" type="number" min={1} max={10} value={draftCount} onChange={(e) => setDraftCount(e.target.value)} />
            </FormField>
          </div>
          <div className={styles.buttons}>
            <Button onClick={handleDraft} disabled={busy}>
              {busy ? "Drafting…" : "Draft with AI"}
            </Button>
          </div>
        </section>
      )}

      {questions.map((q, qi) => (
        <fieldset key={q.key} className={styles.card}>
          <legend className={styles.legend}>Question {qi + 1}</legend>
          <FormField label="Question" htmlFor={`q-${q.key}`} required>
            <input id={`q-${q.key}`} type="text" value={q.text} onChange={(e) => editQuestion(q.key, (x) => ({ ...x, text: e.target.value }))} />
          </FormField>
          <p className={styles.hint}>Options: pick the correct one.</p>
          <ul className={styles.options}>
            {q.options.map((o, oi) => (
              <li key={o.key} className={styles.option}>
                <input
                  type="radio"
                  name={`correct-${q.key}`}
                  checked={o.correct}
                  aria-label={`Option ${oi + 1} is correct`}
                  onChange={() => editQuestion(q.key, (x) => ({ ...x, options: x.options.map((y) => ({ ...y, correct: y.key === o.key })) }))}
                />
                <input
                  type="text"
                  className={styles.optionText}
                  placeholder={`Option ${oi + 1}`}
                  aria-label={`Option ${oi + 1}`}
                  value={o.text}
                  onChange={(e) =>
                    editQuestion(q.key, (x) => ({ ...x, options: x.options.map((y) => (y.key === o.key ? { ...y, text: e.target.value } : y)) }))
                  }
                />
                {q.options.length > 2 && (
                  <Button
                    size="sm"
                    variant="ghost"
                    ariaLabel={`Remove option ${oi + 1}`}
                    onClick={() =>
                      editQuestion(q.key, (x) => {
                        const rest = x.options.filter((y) => y.key !== o.key);
                        if (o.correct) rest[0] = { ...rest[0], correct: true };
                        return { ...x, options: rest };
                      })
                    }
                  >
                    ✕
                  </Button>
                )}
              </li>
            ))}
          </ul>
          <div className={styles.buttons}>
            {q.options.length < 5 && (
              <Button size="sm" onClick={() => editQuestion(q.key, (x) => ({ ...x, options: [...x.options, { key: newKey(), text: "", correct: false }] }))}>
                Add option
              </Button>
            )}
            {questions.length > 1 && (
              <Button size="sm" variant="danger" onClick={() => setQuestions((qs) => qs.filter((x) => x.key !== q.key))}>
                Remove question
              </Button>
            )}
          </div>
        </fieldset>
      ))}

      <div className={styles.buttons}>
        <Button onClick={() => setQuestions((qs) => [...qs, blankQuestion()])}>Add question</Button>
      </div>

      {problems.length > 0 && (
        <Alert tone="error">
          <ul className={styles.problems}>
            {problems.map((p) => (
              <li key={p}>{p}</li>
            ))}
          </ul>
        </Alert>
      )}

      <div className={styles.buttons}>
        <Button type="submit" variant="primary" disabled={busy}>
          {busy ? "Saving…" : existing ? "Save assessment" : "Create assessment"}
        </Button>
        <Button onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
}
