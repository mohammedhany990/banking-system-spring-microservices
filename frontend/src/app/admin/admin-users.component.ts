import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminService, AdminUser } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

/** Users and roles. Suspending someone signs them out; every change records who and why. */
@Component({
  selector: 'app-admin-users',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LabelPipe],
  template: `
  <h1>{{ 'adm.nav.users' | t }}</h1>
  <div class="panel">
    <label>{{ 'adm.search' | t }}
      <input [(ngModel)]="search" name="search" [placeholder]="'adm.searchHint' | t" (keyup.enter)="run()">
    </label>
    <label>{{ 'adm.reason' | t }}<input [(ngModel)]="reason" name="reason" [placeholder]="'adm.reasonHint' | t"></label>
    <button class="action" (click)="run()">{{ 'adm.search' | t }}</button>

    <table class="table" *ngIf="users.length > 0">
      <thead><tr>
        <th>{{ 'adm.name' | t }}</th><th>{{ 'adm.username' | t }}</th><th>{{ 'adm.email' | t }}</th>
        <th>{{ 'adm.role' | t }}</th><th>{{ 'adm.status' | t }}</th><th>{{ 'common.actions' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let u of users">
          <td [attr.data-label]="'adm.name' | t">{{ u.fullName }}</td>
          <td [attr.data-label]="'adm.username' | t">{{ u.username }}</td>
          <td class="muted" [attr.data-label]="'adm.email' | t">{{ u.email }}</td>
          <td [attr.data-label]="'adm.role' | t"><span class="badge">{{ u.role }}</span></td>
          <td [attr.data-label]="'adm.status' | t"><span class="badge" [class.off]="!u.active">{{ (u.active ? 'adm.on' : 'adm.off') | t }}</span></td>
          <td [attr.data-label]="'common.actions' | t">
            <div class="row-actions">
              <select class="role-select" [(ngModel)]="roles[u.id]" [name]="'role' + u.id">
                <option value="CUSTOMER">CUSTOMER</option>
                <option value="ADMIN">ADMIN</option>
              </select>
              <button class="action" (click)="saveRole(u.id)">{{ 'adm.saveRole' | t }}</button>
              <button class="action danger" (click)="toggleActive(u)">{{ (u.active ? 'adm.suspend' : 'adm.reactivate') | t }}</button>
            </div>
          </td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="users.length === 0">{{ 'adm.noResults' | t }}</p>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-notice kind="success" *ngIf="done">{{ done | t }}</app-notice>
  </div>`,
  styles: [`
    :host { display: block; }
    .row-actions { display: flex; align-items: center; gap: 6px; white-space: nowrap; }
    .row-actions select.role-select { width: auto; min-width: 120px; padding: 6px 8px; font-size: 13px; }
  `]
})
export class AdminUsersComponent implements OnInit {
  private admin = inject(AdminService);

  search = '';
  users: AdminUser[] = [];
  roles: Record<number, string> = {};
  reason = '';
  error = '';
  done = '';

  ngOnInit() {
    this.run();
  }

  run() {
    this.error = '';
    this.admin.users(this.search, 0, 30).subscribe({
      next: page => {
        this.users = page.content;
        this.users.forEach(u => this.roles[u.id] = u.role);
      },
      error: e => this.error = errorKey(e)
    });
  }

  saveRole(userId: number) {
    this.error = '';
    this.done = '';
    this.admin.changeRole(userId, this.roles[userId], this.reason.trim()).subscribe({
      next: () => { this.done = 'adm.saved'; this.run(); },
      error: e => this.error = errorKey(e)
    });
  }

  toggleActive(user: AdminUser) {
    this.error = '';
    this.done = '';
    const reason = this.reason.trim();
    if (!reason) {
      this.error = 'adm.reasonRequired';
      return;
    }
    this.admin.setUserActive(user.id, !user.active, reason).subscribe({
      next: () => { this.done = 'adm.saved'; this.run(); },
      error: e => this.error = errorKey(e)
    });
  }
}
