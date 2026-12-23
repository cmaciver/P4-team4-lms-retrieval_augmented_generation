import Link from "next/link";
import { AuthLayout } from "@/components/templates/AuthLayout/AuthLayout";
import { UserRegisterForm } from "@/components/organisms/UserRegisterForm/UserRegisterForm";

/* PAGE: /new-account — sign up as a learner (M1). */
export default function NewAccountPage() {
  return (
    <AuthLayout
      title="Create a learner account"
      subtitle="Browse the catalogue and enroll in courses."
      footer={
        <>
          Already have an account? <Link href="/">Log in</Link>
        </>
      }
    >
      <UserRegisterForm />
    </AuthLayout>
  );
}
