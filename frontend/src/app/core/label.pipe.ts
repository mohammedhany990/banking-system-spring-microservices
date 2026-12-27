import { Pipe, PipeTransform, inject } from '@angular/core';
import { TranslateService } from './translate.service';

@Pipe({ name: 'label', standalone: true, pure: false })
export class LabelPipe implements PipeTransform {
  private translate = inject(TranslateService);

  transform(value: string | null | undefined, group: string): string {
    if (!value) {
      return '';
    }
    const key = `${group}.${value.toLowerCase()}`;
    const text = this.translate.t(key);
    return text === key ? value : text;
  }
}
