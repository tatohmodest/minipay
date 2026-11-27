"use client";

/**
 * Reusable animation building blocks (Motion, formerly "Framer Motion"). Keeping them here means every
 * screen moves with the same rhythm: one spring, one stagger, one reveal.
 */
import { animate, motion, useInView, useMotionValue, useTransform, type Variants } from "motion/react";
import { useEffect, useRef, useState } from "react";
import { money } from "@/lib/api";

/** The house spring: quick, a touch of bounce, settles fast. */
export const spring = { type: "spring", stiffness: 380, damping: 30 } as const;

/** Parent that reveals its <StaggerItem> children one after another. */
export const staggerParent: Variants = {
  hidden: {},
  show: { transition: { staggerChildren: 0.07, delayChildren: 0.05 } },
};
export const fadeUp: Variants = {
  hidden: { opacity: 0, y: 18 },
  show: { opacity: 1, y: 0, transition: { type: "spring", stiffness: 260, damping: 26 } },
};

export function Stagger({ children, className, as = "div" }: {
  children: React.ReactNode; className?: string; as?: "div" | "section" | "main";
}) {
  const M = motion[as];
  return <M className={className} variants={staggerParent} initial="hidden" animate="show">{children}</M>;
}

export function StaggerItem({ children, className, style }: {
  children: React.ReactNode; className?: string; style?: React.CSSProperties;
}) {
  return <motion.div className={className} style={style} variants={fadeUp}>{children}</motion.div>;
}

/** Fades + slides in when scrolled into view (landing page sections). */
export function Reveal({ children, className, delay = 0, y = 28 }: {
  children: React.ReactNode; className?: string; delay?: number; y?: number;
}) {
  return (
    <motion.div className={className} initial={{ opacity: 0, y }} whileInView={{ opacity: 1, y: 0 }}
                viewport={{ once: true, margin: "-60px" }}
                transition={{ type: "spring", stiffness: 140, damping: 22, delay }}>
      {children}
    </motion.div>
  );
}

/** Gently bobbing element (hero phone, floating cards). */
export function Float({ children, className, delay = 0, distance = 10, duration = 5, rotate = 0, style }: {
  children: React.ReactNode; className?: string; delay?: number; distance?: number; duration?: number;
  rotate?: number; style?: React.CSSProperties;
}) {
  return (
    <motion.div className={className} style={{ ...style, rotate }}
                initial={{ opacity: 0, y: 30 }}
                animate={{ opacity: 1, y: [0, -distance, 0] }}
                transition={{ opacity: { duration: 0.6, delay },
                  y: { duration, repeat: Infinity, ease: "easeInOut", delay } }}>
      {children}
    </motion.div>
  );
}

/**
 * Counts from the previous value to the new one (balance after a payment rolls up/down like a
 * banking app). Starts counting when visible.
 */
export function AnimatedMoney({ value, currency, className }: { value: number; currency: string; className?: string }) {
  const ref = useRef<HTMLSpanElement>(null);
  const inView = useInView(ref, { once: true });
  const mv = useMotionValue(0);
  const text = useTransform(mv, (v) => money(roundTo(v, currency), currency));
  const [display, setDisplay] = useState(() => money(0, currency));

  useEffect(() => text.on("change", setDisplay), [text]);
  useEffect(() => {
    if (!inView) return;
    const controls = animate(mv, value, { duration: 0.9, ease: [0.16, 1, 0.3, 1] });
    return () => controls.stop();
  }, [value, inView, mv]);

  return <span ref={ref} className={className}>{display}</span>;
}

/** Same idea for plain numbers / percentages. */
export function AnimatedNumber({ value, suffix = "", prefix = "" }: { value: number; suffix?: string; prefix?: string }) {
  const mv = useMotionValue(0);
  const [display, setDisplay] = useState("0");
  useEffect(() => mv.on("change", (v) => setDisplay(Math.round(v).toLocaleString())), [mv]);
  useEffect(() => {
    const c = animate(mv, value, { duration: 0.8, ease: [0.16, 1, 0.3, 1] });
    return () => c.stop();
  }, [value, mv]);
  return <>{prefix}{display}{suffix}</>;
}

function roundTo(v: number, currency: string): number {
  return currency === "XAF" ? Math.round(v) : Math.round(v * 100) / 100;
}
