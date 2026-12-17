/** Restore only the expected top-level JSON shape, preserving arrays and safe defaults. */
export function parsePersisted<T>(text: string, fallback: T): T {
  try {
    const value: unknown = JSON.parse(text);
    if (Array.isArray(fallback)) return (Array.isArray(value) ? value : fallback) as T;
    if (fallback !== null && typeof fallback === "object") {
      if (value === null || typeof value !== "object" || Array.isArray(value)) return fallback;
      return { ...fallback, ...value } as T;
    }
    return typeof value === typeof fallback ? value as T : fallback;
  } catch {
    return fallback;
  }
}
