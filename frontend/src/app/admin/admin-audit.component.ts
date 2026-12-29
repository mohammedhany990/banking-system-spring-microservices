import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminService, AdminAuditEntry } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LocalDatePipe } from '../core/local-format.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { TranslateService } from '../core/translate.service';
import { NoticeComponent } from '../core/notice.component';

/** Every service's audit table, merged newest first, filterable by action and by who did it. */
@Component({
  selector: 'app-admin-audit',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LocalDatePipe, LabelPipe],
  template: `
  <h1>{{ 'adm.audit.title' | t }}</h1>
  <div class="panel">
    <div class="filters">
      <label>{{ 'adm.audit.action' | t }}
        <input [(ngModel)]="eventType" name="eventType" [placeholder]="'adm.audit.actionHint' | t" (keyup.enter)="run(0)">
      </label>
      <label>{{ 'adm.audit.actor' | t }}
        <input [(ngModel)]="actor" name="actor" [placeholder]="'adm.audit.actorHint' | t" (keyup.enter)="run(0)">
      </label>
    </div>
    <button class="action" (click)="run(0)">{{ 'adm.audit.apply' | t }}</button>
    <button class="action" (click)="clear()">{{ 'history.clear' | t }}</button>

    <table class="table" *ngIf="entries.length > 0">
      <thead><tr>
        <th>{{ 'admin.when' | t }}</th><th>{{ 'adm.audit.source' | t }}</th><th>{{ 'adm.actor' | t }}</th>
        <th>{{ 'admin.event' | t }}</th><th>{{ 'adm.details' | t }}</th><th>{{ 'adm.reason' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let e of entries">
          <td [attr.data-label]="'admin.when' | t"><span class="stamp">{{ e.occurredAt | localDate:'datetime' }}</span></td>
          <td [attr.data-label]="'adm.audit.source' | t">{{ e.source | label:'auditSource' }}</td>
          <td [attr.data-label]="'adm.actor' | t">{{ e.actorUsername }}</td>
          <td [attr.data-label]="'admin.event' | t">{{ e.action | label:'audit' }}</td>
          <td [attr.data-label]="'adm.details' | t">{{ detailsOf(e) }}</td>
          <td class="muted" [attr.data-label]="'adm.reason' | t">{{ e.reason || '—' }}</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="entries.length === 0">{{ 'adm.audit.none' | t }}</p>
    <div class="pager" *ngIf="pages > 1">
      <button class="action" (click)="run(page - 1)" [disabled]="page === 0">‹</button>
      <span class="muted">{{ page + 1 }} / {{ pages }}</span>
      <button class="action" (click)="run(page + 1)" [disabled]="page + 1 >= pages">›</button>
    </div>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
  </div>`,
  styles: [`
    :host { display: block; }
    .filters { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 12px; }
    .pager { display: flex; align-items: center; gap: 10px; margin-top: 12px; }
  `]
})
export class AdminAuditComponent implements OnInit {
  private admin = inject(AdminService);
  private translate = inject(TranslateService);

  entries: AdminAuditEntry[] = [];
  eventType = '';
  actor = '';
  page = 0;
  pages = 0;
  error = '';

  /**
   * What the event did, in the reader's language.
   *
   * A row written before the code existed has only the sentence the service wrote when it happened,
   * which is English; those are shown as they were written rather than blanked, because an audit
   * trail that hides its own history is worse than one that reads oddly.
   */
  detailsOf(entry: AdminAuditEntry): string {
    if (!entry.detailsCode) {
      return entry.details;
    }
    return this.translate.t(`auditDetail.${entry.detailsCode}`)
      .replace('{0}', this.paramOf(entry.detailsParam))
      .replace('{1}', this.paramOf(entry.detailsParam2));
  }

  /** A parameter that is one of the bank's own values is shown in the reader's language, not raw. */
  private paramOf(param: string | null | undefined): string {
    if (!param) {
      return '';
    }
    for (const group of ['accountType', 'device']) {
      const key = `${group}.${param.toLowerCase()}`;
      const text = this.translate.t(key);
      if (text !== key) {
        return text;
      }
    }
    return param;
  }

  ngOnInit() {
    this.run(0);
  }

  run(page: number) {
    this.error = '';
    const typed = this.eventType.trim();
    const action = typed ? (this.translate.keyForValue('audit', typed) ?? typed) : '';
    this.admin.audit({ eventType: action, actor: this.actor.trim(), page, size: 25 }).subscribe({
      next: result => {
        this.entries = result.entries;
        this.page = result.number;
        this.pages = result.totalPages;
      },
      error: e => this.error = errorKey(e)
    });
  }

  clear() {
    this.eventType = '';
    this.actor = '';
    this.run(0);
  }
}
