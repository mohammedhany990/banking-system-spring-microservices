import { Injectable } from '@angular/core';

export type Theme = 'light' | 'dark';

@Injectable({ providedIn: 'root' })
export class ThemeService {
  theme: Theme = this.read();

  private read(): Theme {
    const fromDom = document.documentElement.dataset["theme"];
    return fromDom === 'dark' ? 'dark' : 'light';
  }

  toggle() {
    this.theme = this.theme === 'dark' ? 'light' : 'dark';
    document.documentElement.dataset["theme"] = this.theme;
    try { localStorage.setItem('hb-theme', this.theme); } catch {}
  }
}
