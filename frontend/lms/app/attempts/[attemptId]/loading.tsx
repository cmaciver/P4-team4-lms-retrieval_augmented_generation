import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";

/*
 * Shown while this part of the app loads. Next.js wraps the pages in this folder in
 * <Suspense> using this file, which pages that read the URL (useParams) need.
 */
export default function Loading() {
  return <PageStatus loading />;
}
