import {test} from 'node:test';
import assert from 'node:assert/strict';
import { makeNeonRuntime,NEON_BRANCH_ID } from './staging-neon.mjs';

const db='postgresql://family_api:fixture-only@ep-fixture.us-east-1.aws.neon.tech/wifilimit_staging';
const fixture={NEON_BRANCH_ID,NEON_BRANCH:'main',FAMILY_STAGING_DATABASE_URL:db,DATABASE_URL:db,DATABASE_URL_UNPOOLED:db};
test('Neon staging must be its exact isolated branch',()=>{
  assert.throws(()=>makeNeonRuntime({...fixture,NEON_BRANCH_ID:'different'}),/Dedicated staging branch/);
  assert.throws(()=>makeNeonRuntime({...fixture,NEON_BRANCH:'preview'}),/Dedicated staging branch/);
});
test('Neon must override both injected owner URLs and reject unrelated services',()=>{
  for(const name of ['DATABASE_URL','DATABASE_URL_UNPOOLED']){
    assert.throws(()=>makeNeonRuntime({...fixture,[name]:db.replace('family_api','neondb_owner')}));
    assert.throws(()=>makeNeonRuntime({...fixture,[name]:db.replace('ep-fixture','ep-other')}),/Unscoped/);
    assert.throws(()=>makeNeonRuntime({...fixture,[name]:undefined}));
  }
  assert.throws(()=>makeNeonRuntime({...fixture,NEON_AI_GATEWAY_TOKEN:'not-allowed'}),/Unrelated/);
});
