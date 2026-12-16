import { spawn } from 'node:child_process';

export function escapeMarkup(value: string): string {
  return value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

export function notify(title: string, body: string, icon = 'phone'): Promise<void> {
  if (process.platform !== 'linux') return Promise.resolve();
  return new Promise((resolve) => {
    const child = spawn('notify-send', ['--app-name=Relay', `--icon=${icon}`, '--', title, escapeMarkup(body)], { stdio: 'ignore' });
    child.once('error', () => resolve());
    child.once('close', () => resolve());
  });
}
