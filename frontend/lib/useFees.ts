"use client";

import { useEffect, useState } from "react";
import { api, type Fees } from "./api";

// Shown until the real pricing arrives from the server (GET /api/fees), which is the source of truth.
const DEFAULT: Fees = {
  collectionPercent: 2, payoutPercent: 2, transferPercent: 0,
  limits: { XAF: { withdrawalMin: 1000, withdrawalMax: 500000 } },
};
let cache: Fees | null = null;

export function useFees(): Fees {
  const [fees, setFees] = useState<Fees>(cache ?? DEFAULT);
  useEffect(() => {
    if (cache) return;
    api.fees().then((f) => { cache = f; setFees(f); }).catch(() => {});
  }, []);
  return fees;
}

/** Top-ups are simulated until a real payment provider is connected. Set NEXT_PUBLIC_SANDBOX=false to hide the note. */
export const SANDBOX = process.env.NEXT_PUBLIC_SANDBOX !== "false";
