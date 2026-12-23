import Link from "next/link";
import styles from "./Button.module.css";

/*
 * ATOM: Button
 * If you give it an `href` it renders a link that LOOKS like a button,
 * otherwise a real <button>. `variant` picks the color style.
 * `newTab` opens the link in a new browser tab (for outside websites).
 * `danger` is the red outline style for things like "Delete lesson".
 * `type="submit"` makes it submit the <form> it's in.
 */
type ButtonProps = {
  variant?: "primary" | "secondary" | "danger" | "success" | "ghost";
  size?: "md" | "sm";
  href?: string;
  newTab?: boolean;
  type?: "button" | "submit";
  disabled?: boolean;
  fullWidth?: boolean;
  ariaLabel?: string;
  onClick?: () => void;
  children: React.ReactNode;
};

export function Button({
  variant = "secondary",
  size = "md",
  href,
  newTab = false,
  type = "button",
  disabled = false,
  fullWidth = false,
  ariaLabel,
  onClick,
  children,
}: ButtonProps) {
  const className = [styles.button, styles[variant], size === "sm" && styles.small, fullWidth && styles.full]
    .filter(Boolean)
    .join(" ");

  if (href && !disabled) {
    return (
      <Link
        href={href}
        className={className}
        aria-label={ariaLabel}
        // rel="noopener noreferrer" is a safety habit for links that open new tabs
        {...(newTab && { target: "_blank", rel: "noopener noreferrer" })}
      >
        {children}
      </Link>
    );
  }
  return (
    <button type={type} className={className} onClick={onClick} disabled={disabled} aria-label={ariaLabel}>
      {children}
    </button>
  );
}
