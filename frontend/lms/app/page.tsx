import { Suspense } from "react";
import Link from "next/link";
import { AuthLayout } from "@/components/templates/AuthLayout/AuthLayout";
import { UserLoginForm } from "@/components/organisms/UserLoginForm/UserLoginForm";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";

/* PAGE: / — Log in (M1). */
export default function LoginPage() {
  return (
    <AuthLayout
      title="Log in"
      subtitle="Welcome back. Pick up where you left off."
      footer={
        <>
          New here? <Link href="/new-account">Create a learner account</Link>
        </>
      }
    >
      {/* Suspense: the form reads ?next= from the URL */}
      <Suspense fallback={<PageStatus loading />}>
        <UserLoginForm />
      </Suspense>
    </AuthLayout>
  );
}
