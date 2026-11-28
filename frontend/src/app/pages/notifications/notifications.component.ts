import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AuthService } from '../../core/auth.service';
import { BankingService, AppNotification } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';

@Component({
  selector: 'app-notifications',
  standalone: true,
  imports: [CommonModule, TranslatePipe],
  template: `
  <h1>{{ 'notifications.title' | t }}</h1>
  <div class="panel notif" *ngFor="let n of notifications" [class.unread]="!n.read">
    <div class="row-between">
      <div>
        <strong>{{ n.title }}</strong>
        <div class="muted small-text">{{ n.createdAt | date:'yyyy-MM-dd HH:mm' }}</div>
        <p>{{ n.message }}</p>
      </div>
      <button class="link" *ngIf="!n.read" (click)="markRead(n.id)">{{ 'notifications.markRead' | t }}</button>
    </div>
  </div>
  <p class="muted" *ngIf="notifications.length === 0">{{ 'notifications.empty' | t }}</p>`
})
export class NotificationsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  notifications: AppNotification[] = [];

  ngOnInit() {
    this.load();
  }

  load() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getNotifications(cid).subscribe(n =>
        this.notifications = n.sort((a, b) => b.createdAt.localeCompare(a.createdAt)));
    }
  }

  markRead(id: string) {
    this.banking.markNotificationRead(id).subscribe(() => this.load());
  }
}
