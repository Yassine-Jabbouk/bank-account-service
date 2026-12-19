import { Routes } from '@angular/router';
import { Accounts } from './accounts/accounts';
import { BotUi } from './bot-ui/bot-ui';
import { Home } from './home/home';
import { CreditNew } from './credit/credit-new';
import { MyCredits } from './credit/my-credits';
import { AdvisorRequests } from './advisor/advisor-requests';
import { CreditDashboard } from './advisor/credit-dashboard';
import { OperationsDashboard } from './advisor/operations-dashboard';
import { roleGuard } from './core/role-guard';

export const routes: Routes = [
  { path: '', component: Home },
  { path: 'credits/new', component: CreditNew, canActivate: [roleGuard('CLIENT')] },
  { path: 'credits/mine', component: MyCredits, canActivate: [roleGuard('CLIENT')] },
  { path: 'advisor/requests', component: AdvisorRequests, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'advisor/dashboard', component: CreditDashboard, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'advisor/operations', component: OperationsDashboard, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'accounts', component: Accounts },
  { path: 'bot', component: BotUi },
  { path: '**', redirectTo: '' },
];
