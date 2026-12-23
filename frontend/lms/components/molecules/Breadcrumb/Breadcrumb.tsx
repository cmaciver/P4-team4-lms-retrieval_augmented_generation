import Link from "next/link";
import styles from "./Breadcrumb.module.css";

/*
 * MOLECULE: Breadcrumb — "My Learning › Intro to Java › Modules".
 * Items with an href are links; the last one (current page) is plain text.
 */
type Crumb = { label: string; href?: string };

export function Breadcrumb({ items }: { items: Crumb[] }) {
  return (
    <nav aria-label="Breadcrumb" className={styles.breadcrumb}>
      {items.map((item, i) => (
        // `key` helps React keep track of items in a list — required in .map()
        <span key={item.label}>
          {i > 0 && <span className={styles.separator}>›</span>}
          {item.href ? <Link href={item.href}>{item.label}</Link> : <span>{item.label}</span>}
        </span>
      ))}
    </nav>
  );
}
