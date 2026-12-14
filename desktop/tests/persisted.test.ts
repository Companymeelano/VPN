import { describe, expect, it } from "vitest";
import { parsePersisted } from "../src/shared/persisted";

describe("persisted state", () => {
  it("restores arrays as arrays, not numeric-keyed objects", () => {
    expect(parsePersisted('[{"id":"one"}]', [])).toEqual([{ id: "one" }]);
    expect(Array.isArray(parsePersisted("[]", []))).toBe(true);
  });
  it("merges object settings with defaults", () => {
    expect(parsePersisted('{"a":2}', { a: 1, b: true })).toEqual({ a: 2, b: true });
  });
  it("falls back for bad JSON or incompatible shapes", () => {
    expect(parsePersisted("{", [])).toEqual([]);
    expect(parsePersisted('{"0":"bad"}', [])).toEqual([]);
    expect(parsePersisted('[]', { enabled: true })).toEqual({ enabled: true });
    expect(parsePersisted('null', { enabled: true })).toEqual({ enabled: true });
  });
});
