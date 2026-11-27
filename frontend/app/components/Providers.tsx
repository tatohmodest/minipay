"use client";

import { MotionConfig } from "motion/react";
import { PwaRegister } from "./PwaRegister";

/**
 * App-wide client setup. reducedMotion="user": people who turned on "Reduce motion" in their phone's
 * accessibility settings get instant transitions instead of the animations.
 */
export function Providers({ children }: { children: React.ReactNode }) {
  return (
    <MotionConfig reducedMotion="user">
      <PwaRegister />
      {children}
    </MotionConfig>
  );
}
