import { DatePipe } from '@angular/common';
import { Component, Input } from '@angular/core';
import { ValidationVue } from '../core/modeles';
import { LibellePipe } from './format.pipes';

/** Historique du circuit de validation d'une déclaration. */
@Component({
  selector: 'seap-validations-histo',
  standalone: true,
  imports: [DatePipe, LibellePipe],
  template: `
  @for (v of validations; track $index) {
    <div class="petit ligne"><span class="pastille" [class]="v.decision === 'VALIDE' ? 'VALIDEE' : v.decision === 'REJETE' ? 'REJETEE' : v.decision === 'CONTESTE' ? 'CONTESTEE' : 'A_COMPLETER'">{{ v.decision | libelle }}</span>
      étape {{ v.etape }} · {{ v.validateur }} · {{ v.horodatage | date:'d MMM y HH:mm' }}@if (v.motif) { · « {{ v.motif }} » }</div>
  }`,
  styles: [`.ligne { padding: 3px 0; }`]
})
export class ValidationsHistoComponent { @Input() validations: ValidationVue[] = []; }
