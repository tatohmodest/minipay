"use client";

import { Fragment } from "react";
import { motion } from "motion/react";

/** Headline revealed word by word (each word rises out of a mask). */
export function HeroTitle({ lead, accent }: { lead: string; accent: string }) {
  const words = [...lead.split(" ").map((w) => ({ w, accent: false })), ...accent.split(" ").map((w) => ({ w, accent: true }))];
  return (
    <h1 aria-label={`${lead} ${accent}`}>
      {words.map(({ w, accent: a }, i) => (
        // The space must sit OUTSIDE the inline-block mask, or the browser collapses it.
        <Fragment key={i}>
          <span className="word-mask" aria-hidden>
            <motion.span className={a ? "word accent" : "word"} initial={{ y: "110%" }} animate={{ y: 0 }}
                         transition={{ type: "spring", stiffness: 160, damping: 20, delay: 0.1 + i * 0.07 }}>
              {w}
            </motion.span>
          </span>{" "}
        </Fragment>
      ))}
    </h1>
  );
}

/** Generic "fade up after a delay" for hero pieces. */
export function FadeIn({ children, delay = 0, className }: { children: React.ReactNode; delay?: number; className?: string }) {
  return (
    <motion.div className={className} initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }}
                transition={{ type: "spring", stiffness: 140, damping: 20, delay }}>
      {children}
    </motion.div>
  );
}

/** Endless scrolling strip of features (content is rendered twice so the loop is seamless). */
export function Marquee({ items }: { items: React.ReactNode[] }) {
  return (
    <div className="marquee" aria-label="Features">
      <motion.div className="marquee-track" animate={{ x: ["0%", "-50%"] }}
                  transition={{ duration: 28, ease: "linear", repeat: Infinity }}>
        {[...items, ...items].map((it, i) => <span key={i} aria-hidden={i >= items.length}>{it}</span>)}
      </motion.div>
    </div>
  );
}

/** The phone rises in, then gently bobs. Mouse-over tilts it slightly in 3D. */
export function HeroPhone({ children }: { children: React.ReactNode }) {
  return (
    <motion.div className="lp-phone" initial={{ opacity: 0, y: 120, x: "-50%", rotateX: 18 }}
                animate={{ opacity: 1, y: [0, -12, 0], x: "-50%", rotateX: 0 }}
                whileHover={{ rotateY: -8, rotateX: 4 }}
                transition={{ opacity: { duration: 0.6, delay: 0.5 }, rotateX: { type: "spring", stiffness: 60, damping: 14, delay: 0.5 },
                  y: { duration: 6, repeat: Infinity, ease: "easeInOut", delay: 1.2 } }}
                style={{ transformPerspective: 1000 }}>
      {children}
    </motion.div>
  );
}

/** Floating glass payment cards around the phone, each on its own rhythm. */
export function FloatCard({ className, children, delay, rotate }: {
  className: string; children: React.ReactNode; delay: number; rotate: number;
}) {
  return (
    <motion.div className={`float ${className}`} style={{ rotate }}
                initial={{ opacity: 0, scale: 0.8, y: 40 }}
                animate={{ opacity: 1, scale: 1, y: [0, -14, 0] }}
                whileHover={{ scale: 1.06, rotate: 0 }}
                transition={{ opacity: { delay, duration: 0.5 }, scale: { delay, type: "spring", stiffness: 200, damping: 16 },
                  y: { delay: delay + 0.5, duration: 4 + delay * 2, repeat: Infinity, ease: "easeInOut" } }}>
      {children}
    </motion.div>
  );
}
