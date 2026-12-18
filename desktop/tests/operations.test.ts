import { expect, it } from "vitest";
import { LatestOperation } from "../src/main/operations";

it("serializes lifecycle work and cancels superseded attempts", async () => {
  const operations = new LatestOperation();
  const events: string[] = [];
  let started!: () => void;
  const ready = new Promise<void>((resolve) => { started = resolve; });
  const first = operations.run(async (signal) => {
    events.push("first-start"); started();
    await new Promise<void>((resolve) => signal.addEventListener("abort", () => resolve(), { once: true }));
    events.push("first-aborted");
  });
  await ready;
  const next = operations.run(async () => { events.push("second-start"); });
  await Promise.all([first, next]);
  expect(events).toEqual(["first-start", "first-aborted", "second-start"]);
});
