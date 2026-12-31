import test from 'node:test';
import assert from 'node:assert/strict';

// Synthetic observations. No runtime adapter or login.
const profiles=[
  ['Archer C6','V4','221212','router','gui-limits'],
  ['Archer C6','V4',null,'ap','gui-map'],
  ['Huawei AX2S',null,null,'router','documentation-hours'],
  ['Intelbras W5-1200F',null,null,'router','documentation-model']
];
function inspect(id){
  const observed=profiles.find(row=>id.length===4 && id.every((v,i)=>v===row[i]));
  return {reference:observed?.[4]??'unknown',write:false};
}
test('Documentation and emulated menus never enable device control',()=>{
  for(const row of profiles){
    assert.deepEqual(inspect(row.slice(0,4)),{reference:row[4],write:false});
    for(const i of [1,2,3]){
      const other=row.slice(0,4);
      other[i]='changed';
      assert.equal(inspect(other).reference,'unknown');
    }
  }
  assert.equal(inspect(['Archer C6','V4','221212','ap']).reference,'unknown');
});
