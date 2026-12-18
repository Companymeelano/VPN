/** Serialize core/proxy changes; newer requests cancel in-flight checks and supersede older work. */
export class LatestOperation {
  private tail: Promise<void> = Promise.resolve();
  private controller: AbortController | null = null;

  run(work: (signal: AbortSignal) => Promise<void>): Promise<void> {
    this.controller?.abort();
    const current = new AbortController();
    this.controller = current;
    const task = this.tail.catch(() => undefined).then(async () => {
      if (!current.signal.aborted) await work(current.signal);
    });
    this.tail = task;
    return task;
  }
}
